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
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.prathyushin.musicgallery.data.AudiusCatalogClient
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.NetworkAudioStore
import com.prathyushin.musicgallery.data.RadioBrowserClient
import com.prathyushin.musicgallery.data.ServerProtocol
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.model.PodcastEpisode
import com.prathyushin.musicgallery.podcast.PodcastCategory
import com.prathyushin.musicgallery.podcast.PodcastDirectoryService
import com.prathyushin.musicgallery.podcast.PodcastFeedRepository
import com.prathyushin.musicgallery.data.plugins.PluginStore
import com.prathyushin.musicgallery.data.sources.MusicSourceRegistry
import com.prathyushin.musicgallery.model.Playlist
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Spotify-grade Android Auto Media3 browse tree, context-queue builder, and hybrid voice-search
 * resolver for USB & Wireless/Bluetooth Android Auto head units.
 *
 * Exposes 4 driver-optimized top-level tabs:
 *  1. Home (Quick Play: Shuffle All / Drive Radio, Jump Back In, Streaming shortcuts)
 *  2. Library (Songs, Albums grid, Playlists, Artists)
 *  3. Streaming (Trending Online, Live Radio, Self-Hosted Server, Sandboxed Plugins)
 *  4. Favorites (Shuffle Favorites + liked tracks)
 */
@OptIn(UnstableApi::class)
object AndroidAutoLibraryBrowser {
    const val ROOT_ID = "mg_auto_root"
    const val RECENT_ROOT_ID = "mg_auto_recent_root"

    // 4 top-level Android Auto tabs
    const val NODE_HOME = "mg_auto_home"
    const val NODE_LIBRARY = "mg_auto_library"
    const val NODE_STREAMING = "mg_auto_streaming"
    const val NODE_FAVORITES = "mg_auto_favorites"

    // Library sub-nodes
    const val NODE_SONGS = "mg_auto_songs"
    const val NODE_ALBUMS = "mg_auto_albums"
    const val NODE_PLAYLISTS = "mg_auto_playlists"
    const val NODE_ARTISTS = "mg_auto_artists"

    // Streaming sub-nodes
    const val NODE_STREAM_TRENDING = "mg_auto_stream_trending"
    const val NODE_STREAM_RADIO = "mg_auto_stream_radio"
    const val NODE_STREAM_PODCASTS = "mg_auto_stream_podcasts"
    const val NODE_STREAM_SERVER = "mg_auto_stream_server"
    const val NODE_STREAM_PLUGINS = "mg_auto_stream_plugins"

    // Dynamic drill-down prefixes
    const val PREFIX_ALBUM = "mg_auto_album:"
    const val PREFIX_PLAYLIST = "mg_auto_playlist:"
    const val PREFIX_ARTIST = "mg_auto_artist:"
    const val PREFIX_PODCAST_SHOW = "mg_auto_podshow:"

    // One-tap playable car actions
    const val ACTION_SHUFFLE_ALL = "mg_auto_action:shuffle_all"
    const val ACTION_SHUFFLE_FAVORITES = "mg_auto_action:shuffle_favorites"
    const val ACTION_DRIVE_RADIO = "mg_auto_action:drive_radio"

    // MediaMetadata extras keys for full-queue context restoration
    const val EXTRA_QUEUE_CONTEXT = "mg_auto_queue_context"
    const val EXTRA_SHUFFLE_ON_PLAY = "mg_auto_shuffle_on_play"
    private const val EXTRA_SEARCH_SUPPORTED = "android.media.browse.SEARCH_SUPPORTED"

    // In-memory cache of resolved streaming items so car taps & voice search play immediately
    private val cachedStreamQueues = ConcurrentHashMap<String, List<Track>>()
    private val cachedStreamTracksById = ConcurrentHashMap<String, Track>()
    private val cachedPodcastEpisodesById = ConcurrentHashMap<String, MediaItem>()

    fun rootItem(isRecent: Boolean = false): MediaItem {
        val extras = Bundle().apply {
            putBoolean("android.media.browse.CONTENT_STYLE_SUPPORTED", true)
            putBoolean(EXTRA_SEARCH_SUPPORTED, true)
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
            .setMediaId(if (isRecent) RECENT_ROOT_ID else ROOT_ID)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(if (isRecent) "Recently Played" else "Music Gallery")
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                    .setExtras(extras)
                    .build()
            )
            .build()
    }

    fun isAsyncStreamingNode(parentId: String): Boolean =
        parentId == NODE_STREAM_TRENDING ||
            parentId == NODE_STREAM_RADIO ||
            parentId == NODE_STREAM_PODCASTS ||
            parentId.startsWith(PREFIX_PODCAST_SHOW) ||
            parentId == NODE_STREAM_SERVER ||
            parentId == NODE_STREAM_PLUGINS

    fun getChildren(
        parentId: String,
        tracks: List<Track>,
        favoriteIds: Set<Long>,
        playlists: List<Playlist>,
        recentTrackIds: List<Long> = emptyList()
    ): List<MediaItem> {
        return when {
            parentId == ROOT_ID -> listOf(
                browsableFolder(
                    id = NODE_HOME,
                    title = "Home",
                    subtitle = "Quick Play, Jump Back In & Mixes",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                    gridChildren = false
                ),
                browsableFolder(
                    id = NODE_LIBRARY,
                    title = "Library",
                    subtitle = "${tracks.size} songs · ${playlists.size} playlists",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                    gridChildren = false
                ),
                browsableFolder(
                    id = NODE_STREAMING,
                    title = "Streaming",
                    subtitle = "Online, Radio, Server & Plugins",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS,
                    gridChildren = false
                ),
                browsableFolder(
                    id = NODE_FAVORITES,
                    title = "Favorites",
                    subtitle = "${tracks.count { it.id in favoriteIds }} liked",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS,
                    gridChildren = false
                )
            )

            parentId == RECENT_ROOT_ID -> {
                val byId = tracks.associateBy { it.id }
                val recents = recentTrackIds.mapNotNull { byId[it] }.ifEmpty { tracks.take(10) }
                recents.take(15).map { it.toPlayableMediaItem(contextTag = NODE_SONGS) }
            }

            parentId == NODE_HOME -> buildList {
                // Section 1: Quick Actions (Spotify-style 1-tap car starters)
                add(
                    playableActionItem(
                        id = ACTION_SHUFFLE_ALL,
                        title = "Shuffle All",
                        subtitle = "${tracks.size} songs in your library",
                        groupTitle = "Quick Play",
                        shuffleOnPlay = true
                    )
                )
                add(
                    playableActionItem(
                        id = ACTION_DRIVE_RADIO,
                        title = "Drive Radio Mix",
                        subtitle = "Endless mix tailored for the road",
                        groupTitle = "Quick Play",
                        shuffleOnPlay = true
                    )
                )

                // Section 2: Streaming shortcuts right on Home
                add(
                    browsableFolder(
                        id = NODE_STREAM_TRENDING,
                        title = "Trending Online",
                        subtitle = "Audius open streaming catalog",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                        groupTitle = "Streaming World"
                    )
                )
                add(
                    browsableFolder(
                        id = NODE_STREAM_RADIO,
                        title = "Live Radio",
                        subtitle = "Global ad-free internet stations",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS,
                        groupTitle = "Streaming World"
                    )
                )
                add(
                    browsableFolder(
                        id = NODE_STREAM_PODCASTS,
                        title = "Podcasts",
                        subtitle = "Subscribed shows & episodes (-15s/+30s)",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS,
                        groupTitle = "Streaming World"
                    )
                )
                add(
                    browsableFolder(
                        id = NODE_STREAM_SERVER,
                        title = "My Server",
                        subtitle = "OpenSubsonic / Navidrome / Jellyfin",
                        mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
                        groupTitle = "Streaming World"
                    )
                )

                // Section 3: Jump Back In (Recent or Favorites)
                val byId = tracks.associateBy { it.id }
                val jumpBack = recentTrackIds.mapNotNull { byId[it] }
                    .ifEmpty { tracks.filter { it.id in favoriteIds } }
                    .ifEmpty { tracks }
                    .take(8)
                jumpBack.forEach { t ->
                    add(t.toPlayableMediaItem(contextTag = NODE_SONGS, groupTitle = "Jump Back In"))
                }
            }

            parentId == NODE_LIBRARY -> listOf(
                browsableFolder(
                    id = NODE_SONGS,
                    title = "Songs",
                    subtitle = "${tracks.size} tracks",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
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
                ),
                browsableFolder(
                    id = NODE_ARTISTS,
                    title = "Artists",
                    subtitle = "${tracks.map { it.artist }.distinct().size} artists",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS,
                    gridChildren = false
                )
            )

            parentId == NODE_STREAMING -> listOf(
                browsableFolder(
                    id = NODE_STREAM_TRENDING,
                    title = "Trending Online",
                    subtitle = "Audius open music catalog",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
                ),
                browsableFolder(
                    id = NODE_STREAM_RADIO,
                    title = "Live Radio",
                    subtitle = "High-bitrate music stations",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS
                ),
                browsableFolder(
                    id = NODE_STREAM_PODCASTS,
                    title = "Podcasts",
                    subtitle = "Subscribed RSS shows & top podcasts",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS
                ),
                browsableFolder(
                    id = NODE_STREAM_SERVER,
                    title = "My Server",
                    subtitle = "OpenSubsonic / Jellyfin library",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
                ),
                browsableFolder(
                    id = NODE_STREAM_PLUGINS,
                    title = "Installed Plugins",
                    subtitle = "Sandboxed JS source providers",
                    mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED
                )
            )

            parentId == NODE_SONGS -> buildList {
                if (tracks.isNotEmpty()) {
                    add(
                        playableActionItem(
                            id = ACTION_SHUFFLE_ALL,
                            title = "Shuffle All Songs",
                            subtitle = "${tracks.size} tracks",
                            shuffleOnPlay = true
                        )
                    )
                }
                tracks.forEach { add(it.toPlayableMediaItem(contextTag = NODE_SONGS)) }
            }

            parentId == NODE_FAVORITES -> {
                val favTracks = tracks.filter { it.id in favoriteIds }
                buildList {
                    if (favTracks.isNotEmpty()) {
                        add(
                            playableActionItem(
                                id = ACTION_SHUFFLE_FAVORITES,
                                title = "Shuffle Favorites",
                                subtitle = "${favTracks.size} liked songs",
                                shuffleOnPlay = true
                            )
                        )
                    }
                    favTracks.forEach { add(it.toPlayableMediaItem(contextTag = NODE_FAVORITES)) }
                }
            }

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

            parentId == NODE_ARTISTS -> tracks
                .groupBy { it.artist.trim().ifBlank { "Unknown Artist" } }
                .entries
                .sortedBy { it.key.lowercase() }
                .map { (artistName, artistTracks) ->
                    browsableFolder(
                        id = "$PREFIX_ARTIST$artistName",
                        title = artistName,
                        subtitle = "${artistTracks.size} songs",
                        mediaType = MediaMetadata.MEDIA_TYPE_ARTIST,
                        artworkUri = artistTracks.firstOrNull()?.artworkUri,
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
                tracks.filter { it.albumId == albumId }.map { it.toPlayableMediaItem(contextTag = parentId) }
            }

            parentId.startsWith(PREFIX_ARTIST) -> {
                val artistName = parentId.removePrefix(PREFIX_ARTIST)
                tracks.filter { it.artist.trim().equals(artistName, ignoreCase = true) }
                    .map { it.toPlayableMediaItem(contextTag = parentId) }
            }

            parentId.startsWith(PREFIX_PLAYLIST) -> {
                val playlistId = parentId.removePrefix(PREFIX_PLAYLIST).toLongOrNull() ?: return emptyList()
                val pl = playlists.firstOrNull { it.id == playlistId } ?: return emptyList()
                val byId = tracks.associateBy { it.id }
                pl.trackIds.mapNotNull { byId[it]?.toPlayableMediaItem(contextTag = parentId) }
            }

            else -> emptyList()
        }
    }

    /**
     * Loads live online streaming items for Android Auto's Streaming tab asynchronously on IO,
     * caching resolved queues so tapping any song loads the entire streaming feed as a queue.
     */
    suspend fun fetchStreamingChildren(context: Context, parentId: String): List<MediaItem> =
        withContext(Dispatchers.IO) {
            val tracks: List<Track> = when (parentId) {
                NODE_STREAM_TRENDING -> {
                    AudiusCatalogClient.searchTracks("", limit = 25, offset = 0)
                        .getOrDefault(emptyList())
                        .map { it.toTrack() }
                }
                NODE_STREAM_RADIO -> {
                    RadioBrowserClient.searchStations(query = "music", limit = 24)
                        .getOrDefault(emptyList())
                        .map { RadioBrowserClient.toTrack(it) }
                }
                NODE_STREAM_PODCASTS -> {
                    val savedFeeds = runCatching { SessionStore(context).getSavedPodcastFeeds() }.getOrDefault(emptyList())
                    val showItems = mutableListOf<MediaItem>()
                    if (savedFeeds.isNotEmpty()) {
                        savedFeeds.take(12).forEach { feedUrl ->
                            val feed = PodcastFeedRepository().load(feedUrl).getOrNull()
                            if (feed != null) {
                                showItems += browsableFolder(
                                    id = "$PREFIX_PODCAST_SHOW$feedUrl",
                                    title = feed.show.title,
                                    subtitle = "${feed.episodes.size} episodes · ${feed.show.author}",
                                    mediaType = MediaMetadata.MEDIA_TYPE_PODCAST,
                                    artworkUri = feed.show.artworkUrl
                                )
                            }
                        }
                    }
                    if (showItems.isEmpty()) {
                        val topShows = runCatching {
                            PodcastDirectoryService.browseCategory(PodcastCategory.TRENDING, limit = 16)
                        }.getOrDefault(emptyList())
                        topShows.forEach { item ->
                            val feedUrl = item.feedUrl.orEmpty()
                            if (feedUrl.isNotBlank()) {
                                showItems += browsableFolder(
                                    id = "$PREFIX_PODCAST_SHOW$feedUrl",
                                    title = item.title,
                                    subtitle = item.author.ifBlank { item.genre },
                                    mediaType = MediaMetadata.MEDIA_TYPE_PODCAST,
                                    artworkUri = item.artworkUrl
                                )
                            }
                        }
                    }
                    return@withContext showItems
                }
                NODE_STREAM_SERVER -> {
                    val cfg = NetworkAudioStore(context).loadServerConfig()
                    if (!cfg.isConfigured) {
                        emptyList()
                    } else {
                        val srcId = if (cfg.protocol == ServerProtocol.JELLYFIN) "jellyfin" else "opensubsonic"
                        MusicSourceRegistry.get(srcId)?.browse(context, "recent", 30)?.getOrNull().orEmpty()
                    }
                }
                NODE_STREAM_PLUGINS -> {
                    runCatching { PluginStore(context).syncEnabledPluginsToRegistry() }
                    MusicSourceRegistry.allProviders()
                        .filter { it.sourceId.startsWith("plugin:") }
                        .flatMap { it.browse(context, "featured", 15).getOrNull().orEmpty() }
                        .distinctBy { it.resolvedStableKey() }
                }
                else -> if (parentId.startsWith(PREFIX_PODCAST_SHOW)) {
                    val feedUrl = parentId.removePrefix(PREFIX_PODCAST_SHOW)
                    val feed = PodcastFeedRepository().load(feedUrl).getOrNull() ?: return@withContext emptyList()
                    val epItems = feed.episodes.take(25).mapNotNull { ep ->
                        val url = ep.audioUrl?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        ep.toPlayablePodcastMediaItem(
                            showTitle = feed.show.title,
                            audioUrl = url,
                            fallbackArtwork = feed.show.artworkUrl,
                            contextTag = parentId
                        ).also { cachedPodcastEpisodesById[it.mediaId] = it }
                    }
                    return@withContext epItems
                } else {
                    emptyList()
                }
            }

            if (tracks.isNotEmpty()) {
                cachedStreamQueues[parentId] = tracks
                tracks.forEach { cachedStreamTracksById[it.id.toString()] = it }
            }
            tracks.map { it.toPlayableMediaItem(contextTag = parentId) }
        }

    fun getItem(
        mediaId: String,
        tracks: List<Track>,
        favoriteIds: Set<Long>,
        playlists: List<Playlist>
    ): MediaItem? {
        if (mediaId == ROOT_ID) return rootItem(false)
        if (mediaId == RECENT_ROOT_ID) return rootItem(true)
        val topLevel = getChildren(ROOT_ID, tracks, favoriteIds, playlists).firstOrNull { it.mediaId == mediaId }
        if (topLevel != null) return topLevel
        val cachedPod = cachedPodcastEpisodesById[mediaId]
        if (cachedPod != null) return cachedPod
        val cachedStream = cachedStreamTracksById[mediaId]
        if (cachedStream != null) return cachedStream.toPlayableMediaItem()
        val trackId = mediaId.toLongOrNull()
        if (trackId != null) {
            return tracks.firstOrNull { it.id == trackId }?.toPlayableMediaItem()
        }
        return null
    }

    fun search(query: String, tracks: List<Track>): List<MediaItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return tracks.take(25).map { it.toPlayableMediaItem(contextTag = NODE_SONGS) }
        return tracks.filter { t ->
            t.title.lowercase().contains(q) ||
                t.artist.lowercase().contains(q) ||
                t.album.lowercase().contains(q)
        }.take(40).map { it.toPlayableMediaItem(contextTag = NODE_SONGS) }
    }

    /**
     * Hybrid hands-free search for Android Auto & Google Assistant ("Hey Google, play X on Music Gallery").
     * Searches local device library first, then augments with Audius, Connected Servers, Plugins, and Live Radio.
     */
    suspend fun searchHybrid(
        context: Context,
        query: String,
        localTracks: List<Track>
    ): List<MediaItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        val localHits = search(clean, localTracks)
        if (clean.length < 2) return@withContext localHits

        runCatching { PluginStore(context).syncEnabledPluginsToRegistry() }

        val remoteTracks = coroutineScope {
            val audiusDef = async {
                runCatching {
                    AudiusCatalogClient.searchTracks(clean, limit = 10, offset = 0)
                        .getOrDefault(emptyList())
                        .map { it.toTrack() }
                }.getOrDefault(emptyList())
            }
            val registryDef = async {
                runCatching {
                    MusicSourceRegistry.allProviders()
                        .filter { it.sourceId != "audius" }
                        .flatMap { it.search(context, clean, 6).getOrNull().orEmpty() }
                }.getOrDefault(emptyList())
            }
            val radioDef = async {
                if (clean.contains("radio", ignoreCase = true) || clean.contains("fm", ignoreCase = true)) {
                    runCatching {
                        RadioBrowserClient.searchStations(query = clean, limit = 6)
                            .getOrDefault(emptyList())
                            .map { RadioBrowserClient.toTrack(it) }
                    }.getOrDefault(emptyList())
                } else emptyList()
            }
            (audiusDef.await() + registryDef.await() + radioDef.await()).distinctBy { it.resolvedStableKey() }
        }

        val searchContextKey = "search:${clean.lowercase()}"
        if (remoteTracks.isNotEmpty()) {
            cachedStreamQueues[searchContextKey] = remoteTracks
            remoteTracks.forEach { cachedStreamTracksById[it.id.toString()] = it }
        }

        val remoteItems = remoteTracks.map { it.toPlayableMediaItem(contextTag = searchContextKey) }
        (localHits + remoteItems).take(40)
    }

    /**
     * Resolves a car selection into a full Spotify-style queue + starting index.
     * Supports 1-tap actions (Shuffle All, Shuffle Favorites, Drive Radio) as well as
     * full-album, full-playlist, full-artist, favorites, and streaming-feed playback.
     */
    fun buildContextQueue(
        requested: List<MediaItem>,
        tracks: List<Track>,
        favoriteIds: Set<Long>,
        playlists: List<Playlist>
    ): Triple<List<MediaItem>, Int, Boolean> {
        val primary = requested.firstOrNull()
            ?: return Triple(tracks.take(50).map { it.toPlayableMediaItem(NODE_SONGS) }, 0, false)

        // 1. Handle 1-tap car quick actions
        when (primary.mediaId) {
            ACTION_SHUFFLE_ALL -> {
                val shuffled = tracks.shuffled().take(100)
                return Triple(shuffled.map { it.toPlayableMediaItem(NODE_SONGS) }, 0, true)
            }
            ACTION_SHUFFLE_FAVORITES -> {
                val favs = tracks.filter { it.id in favoriteIds }.shuffled()
                val source = favs.ifEmpty { tracks.shuffled().take(50) }
                return Triple(source.map { it.toPlayableMediaItem(NODE_FAVORITES) }, 0, true)
            }
            ACTION_DRIVE_RADIO -> {
                val favs = tracks.filter { it.id in favoriteIds }
                val mixed = (favs.shuffled().take(15) + tracks.shuffled().take(45)).distinctBy { it.id }
                return Triple(mixed.map { it.toPlayableMediaItem(NODE_SONGS) }, 0, true)
            }
        }

        // 2. If multiple items were explicitly passed (e.g. from phone controller), resolve them directly
        if (requested.size > 1) {
            return Triple(resolvePlayableItems(requested, tracks), 0, false)
        }

        // 3. Single item tapped on Android Auto -> expand its full context queue!
        val contextTag = primary.mediaMetadata.extras?.getString(EXTRA_QUEUE_CONTEXT).orEmpty()
        val targetId = primary.mediaId

        val contextTracks: List<Track> = when {
            contextTag.startsWith(PREFIX_ALBUM) -> {
                val albumId = contextTag.removePrefix(PREFIX_ALBUM).toLongOrNull()
                if (albumId != null) tracks.filter { it.albumId == albumId } else emptyList()
            }
            contextTag.startsWith(PREFIX_PLAYLIST) -> {
                val plId = contextTag.removePrefix(PREFIX_PLAYLIST).toLongOrNull()
                val pl = playlists.firstOrNull { it.id == plId }
                val byId = tracks.associateBy { it.id }
                pl?.trackIds?.mapNotNull { byId[it] }.orEmpty()
            }
            contextTag.startsWith(PREFIX_ARTIST) -> {
                val artist = contextTag.removePrefix(PREFIX_ARTIST)
                tracks.filter { it.artist.trim().equals(artist, ignoreCase = true) }
            }
            contextTag == NODE_FAVORITES -> tracks.filter { it.id in favoriteIds }
            contextTag == NODE_SONGS -> tracks
            contextTag.isNotBlank() && cachedStreamQueues.containsKey(contextTag) -> {
                cachedStreamQueues[contextTag].orEmpty()
            }
            else -> emptyList()
        }

        if (contextTracks.isNotEmpty()) {
            val startIdx = contextTracks.indexOfFirst { it.id.toString() == targetId }.coerceAtLeast(0)
            // Keep queue window reasonable (up to 150 items centered around startIdx) for instant IPC
            val windowStart = (startIdx - 25).coerceAtLeast(0)
            val windowEnd = (windowStart + 150).coerceAtMost(contextTracks.size)
            val sliced = contextTracks.subList(windowStart, windowEnd)
            val adjustedIndex = (startIdx - windowStart).coerceIn(0, (sliced.size - 1).coerceAtLeast(0))
            return Triple(sliced.map { it.toPlayableMediaItem(contextTag) }, adjustedIndex, false)
        }

        // Fallback: single resolved item (local or cached stream)
        val resolvedSingle = resolvePlayableItems(listOf(primary), tracks)
        return Triple(resolvedSingle, 0, false)
    }

    fun resolvePlayableItems(
        requested: List<MediaItem>,
        tracks: List<Track>
    ): List<MediaItem> {
        val byId = tracks.associateBy { it.id.toString() }
        return requested.map { item ->
            if (item.localConfiguration?.uri != null && item.localConfiguration?.uri != Uri.EMPTY) {
                item
            } else {
                cachedPodcastEpisodesById[item.mediaId]
                    ?: byId[item.mediaId]?.toPlayableMediaItem()
                    ?: cachedStreamTracksById[item.mediaId]?.toPlayableMediaItem()
                    ?: item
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

    fun Track.toPlayableMediaItem(
        contextTag: String = NODE_SONGS,
        groupTitle: String? = null
    ): MediaItem {
        val rawUri = contentUri.orEmpty()
        val uri = if (rawUri.isNotBlank()) Uri.parse(rawUri) else Uri.EMPTY
        val artUri = artworkUri?.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        val isRemote = isRemoteStream ||
            rawUri.startsWith("http", ignoreCase = true) ||
            rawUri.startsWith("mg-stream://", ignoreCase = true) ||
            rawUri.startsWith("mg://", ignoreCase = true)
        val isHls = rawUri.contains(".m3u8", ignoreCase = true) ||
            rawUri.startsWith("mg-stream://soundcloud/", ignoreCase = true)
        val resolvedSource = resolvedSource()

        val extras = Bundle().apply {
            putString(EXTRA_QUEUE_CONTEXT, contextTag)
            putString("mg_stable_track_key", resolvedStableKey())
            putString("mg_source_type", resolvedSource.sourceType)
            when (resolvedSource) {
                is TrackSource.SelfHosted -> {
                    putString("mg_remote_item_id", resolvedSource.remoteItemId)
                    putString("mg_server_protocol", resolvedSource.protocol)
                }
                is TrackSource.OpenCatalog -> putString("mg_remote_item_id", resolvedSource.remoteItemId)
                is TrackSource.PluginStream -> putString("mg_remote_item_id", resolvedSource.remoteItemId)
                else -> Unit
            }
            serverLoudnessDb?.let { putFloat("mg_server_loudness_db", it) }
            if (!groupTitle.isNullOrBlank()) {
                putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, groupTitle)
            }
        }

        val builder = MediaItem.Builder()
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
                    .setExtras(extras)
                    .build()
            )
        if (isRemote) {
            builder.setCustomCacheKey(resolvedStableKey())
        }
        if (isHls) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return builder.build()
    }

    private fun playableActionItem(
        id: String,
        title: String,
        subtitle: String,
        groupTitle: String? = null,
        shuffleOnPlay: Boolean = false
    ): MediaItem {
        val extras = Bundle().apply {
            putBoolean(EXTRA_SHUFFLE_ON_PLAY, shuffleOnPlay)
            if (!groupTitle.isNullOrBlank()) {
                putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, groupTitle)
            }
        }
        return MediaItem.Builder()
            .setMediaId(id)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(title)
                    .setSubtitle(subtitle)
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_PLAYLIST)
                    .setExtras(extras)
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
        gridChildren: Boolean = false,
        groupTitle: String? = null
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
            if (!groupTitle.isNullOrBlank()) {
                putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, groupTitle)
            }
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

    internal fun PodcastEpisode.toPlayablePodcastMediaItem(
        showTitle: String,
        audioUrl: String,
        fallbackArtwork: String? = null,
        contextTag: String? = null
    ): MediaItem {
        val extras = Bundle().apply {
            if (!contextTag.isNullOrBlank()) putString(EXTRA_QUEUE_CONTEXT, contextTag)
        }
        val art = artworkUrl?.takeIf { it.isNotBlank() } ?: fallbackArtwork
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(showTitle)
            .setAlbumTitle(showTitle)
            .setArtworkUri(art?.let { runCatching { Uri.parse(it) }.getOrNull() })
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
            .setExtras(extras)
            .build()
        return MediaItem.Builder()
            .setMediaId("episode:$id")
            .setUri(audioUrl)
            .setMediaMetadata(metadata)
            .build()
    }
}
