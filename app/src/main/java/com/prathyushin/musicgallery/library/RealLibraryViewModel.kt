package com.prathyushin.musicgallery.library

import android.app.Application
import android.content.ContentUris
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.prathyushin.musicgallery.data.MonthlyRecap
import com.prathyushin.musicgallery.data.IndicSearchDatabase
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.DuplicateGroup
import com.prathyushin.musicgallery.data.LibraryHygiene
import com.prathyushin.musicgallery.data.RecapEngine
import com.prathyushin.musicgallery.data.StreaksAndBadges
import com.prathyushin.musicgallery.data.WeeklyDiscoveryDrop
import com.prathyushin.musicgallery.data.WeeklyDiscoveryEngine
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.data.CatalogTrack
import com.prathyushin.musicgallery.data.TrackMetadataFetcher
import com.prathyushin.musicgallery.data.TrackResolverStore
import com.prathyushin.musicgallery.data.WantedTracksStore
import com.prathyushin.musicgallery.data.YearlyWrapData
import java.util.Calendar
import com.prathyushin.musicgallery.model.AlbumGroup
import com.prathyushin.musicgallery.model.ArtistGroup
import com.prathyushin.musicgallery.model.FolderGroup
import com.prathyushin.musicgallery.model.ListeningStats
import com.prathyushin.musicgallery.model.Playlist
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.radio.ContentFingerprint
import com.prathyushin.musicgallery.radio.LibraryIndexWorker
import com.prathyushin.musicgallery.radio.RadioEventType
import com.prathyushin.musicgallery.radio.RadioQueueRanker
import com.prathyushin.musicgallery.radio.SmartQueueDatabase
import com.prathyushin.musicgallery.radio.CuratedMix
import com.prathyushin.musicgallery.radio.DaylistMix
import com.prathyushin.musicgallery.radio.MusicMood
import com.prathyushin.musicgallery.radio.TrackFilter
import com.prathyushin.musicgallery.radio.VibeRecommendationEngine
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class RealLibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val db = MusicGalleryDatabase(application.applicationContext)
    private val smartQueueDb = SmartQueueDatabase.getInstance(application.applicationContext)
    val recoDao: com.prathyushin.musicgallery.recommendation.ondevice.RecoDao by lazy {
        com.prathyushin.musicgallery.recommendation.ondevice.RecoDao(db.writableDatabase).also { it.ensureSchema() }
    }
    val recommendationEngine: com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine by lazy {
        com.prathyushin.musicgallery.recommendation.ondevice.RecommendationEngine(recoDao)
    }
    private val indicSearchDb = IndicSearchDatabase(application.applicationContext)
    private val trackResolverStore = TrackResolverStore(application.applicationContext)
    private val sessionPenalties = mutableMapOf<Long, Float>()

    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    private val _albums = MutableStateFlow<List<AlbumGroup>>(emptyList())
    val albums: StateFlow<List<AlbumGroup>> = _albums.asStateFlow()

    private val _artists = MutableStateFlow<List<ArtistGroup>>(emptyList())
    val artists: StateFlow<List<ArtistGroup>> = _artists.asStateFlow()

    private val _folders = MutableStateFlow<List<FolderGroup>>(emptyList())
    val folders: StateFlow<List<FolderGroup>> = _folders.asStateFlow()

    private val _recentlyAdded = MutableStateFlow<List<Track>>(emptyList())
    val recentlyAdded: StateFlow<List<Track>> = _recentlyAdded.asStateFlow()

    private val _mostPlayed = MutableStateFlow<List<Track>>(emptyList())
    val mostPlayed: StateFlow<List<Track>> = _mostPlayed.asStateFlow()

    private val _recentlyPlayed = MutableStateFlow<List<Track>>(emptyList())
    val recentlyPlayed: StateFlow<List<Track>> = _recentlyPlayed.asStateFlow()

    private val _favorites = MutableStateFlow<Set<Long>>(emptySet())
    val favorites: StateFlow<Set<Long>> = _favorites.asStateFlow()

    private val _playlists = MutableStateFlow<List<Playlist>>(emptyList())
    val playlists: StateFlow<List<Playlist>> = _playlists.asStateFlow()

    private val _ghostTracks = MutableStateFlow<List<CatalogTrack>>(emptyList())
    val ghostTracks: StateFlow<List<CatalogTrack>> = _ghostTracks.asStateFlow()

    private val _weeklyStats = MutableStateFlow(ListeningStats())
    val weeklyStats: StateFlow<ListeningStats> = _weeklyStats.asStateFlow()

    private val initialCal = Calendar.getInstance()
    private val currentYear = initialCal.get(Calendar.YEAR)
    private val currentMonth = initialCal.get(Calendar.MONTH) + 1

    private val _selectedRecapMonth = MutableStateFlow(currentYear to currentMonth)
    val selectedRecapMonth: StateFlow<Pair<Int, Int>> = _selectedRecapMonth.asStateFlow()

    private val _availableRecapMonths = MutableStateFlow(listOf(currentYear to currentMonth))
    val availableRecapMonths: StateFlow<List<Pair<Int, Int>>> = _availableRecapMonths.asStateFlow()

    private val _monthlyRecap = MutableStateFlow(MonthlyRecap(year = currentYear, month = currentMonth))
    val monthlyRecap: StateFlow<MonthlyRecap> = _monthlyRecap.asStateFlow()

    private val _yearlyWrap = MutableStateFlow(YearlyWrapData(year = currentYear))
    val yearlyWrap: StateFlow<YearlyWrapData> = _yearlyWrap.asStateFlow()

    private val _streaksAndBadges = MutableStateFlow(StreaksAndBadges())
    val streaksAndBadges: StateFlow<StreaksAndBadges> = _streaksAndBadges.asStateFlow()

    private val _duplicateGroups = MutableStateFlow<List<DuplicateGroup>>(emptyList())
    val duplicateGroups: StateFlow<List<DuplicateGroup>> = _duplicateGroups.asStateFlow()

    private val _weatherMix = MutableStateFlow<CuratedMix?>(null)
    val weatherMix: StateFlow<CuratedMix?> = _weatherMix.asStateFlow()

    private val _habitMix = MutableStateFlow<CuratedMix?>(null)
    val habitMix: StateFlow<CuratedMix?> = _habitMix.asStateFlow()

    private val _daylistMix = MutableStateFlow<DaylistMix?>(null)
    val daylistMix: StateFlow<DaylistMix?> = _daylistMix.asStateFlow()

    private val _weeklyDiscoveryDrop = MutableStateFlow<WeeklyDiscoveryDrop?>(null)
    val weeklyDiscoveryDrop: StateFlow<WeeklyDiscoveryDrop?> = _weeklyDiscoveryDrop.asStateFlow()

    private val _rediscoverMix = MutableStateFlow<CuratedMix?>(null)
    val rediscoverMix: StateFlow<CuratedMix?> = _rediscoverMix.asStateFlow()

    private val _deepCutsMix = MutableStateFlow<CuratedMix?>(null)
    val deepCutsMix: StateFlow<CuratedMix?> = _deepCutsMix.asStateFlow()

    private val _constellationMix = MutableStateFlow<CuratedMix?>(null)
    val constellationMix: StateFlow<CuratedMix?> = _constellationMix.asStateFlow()

    private val _energyFlowMix = MutableStateFlow<CuratedMix?>(null)
    val energyFlowMix: StateFlow<CuratedMix?> = _energyFlowMix.asStateFlow()

    private val _similarTracks = MutableStateFlow<List<Track>>(emptyList())
    val similarTracks: StateFlow<List<Track>> = _similarTracks.asStateFlow()

    private val _indexedTrackCount = MutableStateFlow(0)
    val indexedTrackCount: StateFlow<Int> = _indexedTrackCount.asStateFlow()

    private val _allDiscoveredFolders = MutableStateFlow<List<String>>(emptyList())
    val allDiscoveredFolders: StateFlow<List<String>> = _allDiscoveredFolders.asStateFlow()

    private val _excludedFolders = MutableStateFlow<Set<String>>(emptySet())
    val excludedFolders: StateFlow<Set<String>> = _excludedFolders.asStateFlow()

    private val sessionStore = SessionStore(application.applicationContext)

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    fun scanLibrary() {
        viewModelScope.launch(Dispatchers.IO) {
            _isScanning.value = true
            try {
                val overrides = db.getTrackOverrides()
                val excluded = sessionStore.getExcludedFolders()
                _excludedFolders.value = excluded
                val rawAudio = queryDeviceAudio()
                _allDiscoveredFolders.value = rawAudio
                    .map { it.folderPath }
                    .filter { it.isNotBlank() }
                    .distinct()
                    .sorted()

                val scanned = rawAudio
                    .filter { it.folderPath !in excluded }
                    .map { track ->
                        val ov = overrides[track.id]
                        if (ov != null) {
                            track.copy(
                                title = ov.title.ifBlank { track.title },
                                artist = ov.artist.ifBlank { track.artist },
                                album = ov.album.ifBlank { track.album },
                                year = if (ov.year > 0) ov.year else track.year
                            )
                        } else track
                    }
                _tracks.value = scanned
                buildGroups(scanned)
                refreshUserData(scanned)
                runCatching { indicSearchDb.indexTracks(scanned) }
                runCatching {
                    trackResolverStore.migrateWanted(WantedTracksStore.load(getApplication()))
                    trackResolverStore.autoFulfillFromLocal(scanned)
                    _ghostTracks.value = trackResolverStore.ghostTracks()
                }
                syncSmartQueueIndex(scanned)
                autoEnrichMissingArtistsInBackground(scanned)
            } catch (e: Throwable) {
                android.util.Log.w("RealLibraryViewModel", "scanLibrary failed safely", e)
            } finally {
                _isScanning.value = false
            }
        }
    }

    fun toggleFavorite(trackId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.toggleFavorite(trackId)
            _favorites.value = db.getFavoriteIds()
        }
    }

    fun createPlaylist(name: String) {
        viewModelScope.launch(Dispatchers.IO) {
            db.createPlaylist(name)
            _playlists.value = db.getPlaylists()
        }
    }

    fun upsertPlaylistWithTracks(
        name: String,
        trackIds: List<Long>
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val cleanName = name.trim().ifBlank { "Imported Playlist" }
            val existing = db.getPlaylists().firstOrNull { it.name.equals(cleanName, ignoreCase = true) }
            val playlistId = existing?.id ?: db.createPlaylist(cleanName)
            if (playlistId > 0L) {
                val existingIds = existing?.trackIds?.toSet().orEmpty()
                trackIds.distinct().forEach { tid ->
                    if (tid !in existingIds) {
                        db.addTrackToPlaylist(playlistId, tid)
                    }
                }
            }
            _playlists.value = db.getPlaylists()
        }
    }

    fun createPlaylistWithTracks(
        name: String,
        trackIds: List<Long>,
        catalogIds: List<Long> = emptyList()
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val playlistId = db.createPlaylist(name)
            if (playlistId > 0L) {
                trackIds.distinct().forEach { tid ->
                    db.addTrackToPlaylist(playlistId, tid)
                }
                if (catalogIds.isNotEmpty()) {
                    runCatching { trackResolverStore.recordPlaylistEntries(playlistId, catalogIds) }
                }
            }
            _playlists.value = db.getPlaylists()
            runCatching { _ghostTracks.value = trackResolverStore.ghostTracks() }
        }
    }

    fun refreshGhostTracks() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                trackResolverStore.migrateWanted(WantedTracksStore.load(getApplication()))
                _ghostTracks.value = trackResolverStore.ghostTracks()
            }
        }
    }

    fun rescanGhostsNow(onResult: (Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val fulfilledCount = runCatching {
                trackResolverStore.migrateWanted(WantedTracksStore.load(getApplication()))
                val fulfilled = trackResolverStore.autoFulfillFromLocal(_tracks.value)
                _ghostTracks.value = trackResolverStore.ghostTracks()
                fulfilled.size
            }.getOrDefault(0)
            withContext(Dispatchers.Main) {
                onResult(fulfilledCount)
            }
        }
    }

    fun clearGhostTracks() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                trackResolverStore.clearGhosts()
                WantedTracksStore.clear(getApplication())
                _ghostTracks.value = emptyList()
            }
        }
    }

    fun deletePlaylist(playlistId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deletePlaylist(playlistId)
            _playlists.value = db.getPlaylists()
        }
    }

    fun renamePlaylist(playlistId: Long, newName: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            db.renamePlaylist(playlistId, clean)
            _playlists.value = db.getPlaylists()
        }
    }

    fun renameAlbum(albumId: Long, oldAlbumName: String, newAlbumName: String) {
        val clean = newAlbumName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val updated = _tracks.value.map { t ->
                val matches = (albumId != 0L && t.albumId == albumId) ||
                    (albumId == 0L && t.album.equals(oldAlbumName, ignoreCase = true))
                if (matches) {
                    db.saveTrackOverride(t.id, t.title, t.artist, clean, t.year)
                    t.copy(album = clean)
                } else t
            }
            _tracks.value = updated
            runCatching { indicSearchDb.indexTracks(updated) }
            buildGroups(updated)
            refreshUserData(updated)
        }
    }

    fun addTrackToPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.addTrackToPlaylist(playlistId, trackId)
            _playlists.value = db.getPlaylists()
        }
    }

    fun removeTrackFromPlaylist(playlistId: Long, trackId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.removeTrackFromPlaylist(playlistId, trackId)
            _playlists.value = db.getPlaylists()
        }
    }

    fun updateTrackMetadata(trackId: Long, title: String, artist: String, album: String, year: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            db.saveTrackOverride(trackId, title, artist, album, year)
            val updated = _tracks.value.map { t ->
                if (t.id == trackId) {
                    t.copy(
                        title = title.trim().ifBlank { t.title },
                        artist = artist.trim().ifBlank { t.artist },
                        album = album.trim().ifBlank { t.album },
                        year = if (year > 0) year else t.year
                    )
                } else t
            }
            _tracks.value = updated
            runCatching { indicSearchDb.indexTracks(updated) }
            buildGroups(updated)
            refreshUserData(updated)
        }
    }

    fun recordListeningTime(track: Track, listenedMs: Long) {
        if (listenedMs < com.prathyushin.musicgallery.playback.ListeningTimeTracker.MIN_LOGGABLE_MS) return
        // Strict Music <-> Podcast separation: never pollute Music Recently Played or Stats with Podcasts
        if (com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.isPodcastTrack(track)) return
        viewModelScope.launch(Dispatchers.IO) {
            db.recordPlay(track, listenedMs)
            refreshUserData(_tracks.value)
        }
    }

    fun recordTrackPlay(track: Track) {
        recordListeningTime(track, track.durationMs)
    }

    /**
     * Trains MusicGallery's on-device recommendation engines (`SmartQueueDatabase`, `RecoDao`,
     * and `HybridEndlessQueueEngine`) using qualified listening signals from the Brave-Shielded
     * YT Client sandbox so Daylist, Moods, Radio, and Taste Vectors learn from YT Client plays.
     */
    fun recordUnifiedListeningEvent(
        track: Track,
        playedMs: Long,
        durationMs: Long,
        isCompleted: Boolean,
        isEarlySkip: Boolean,
        prevTrackKey: String? = null,
        isReplay: Boolean = false,
        sessionId: String? = null
    ) {
        if (playedMs < 3_000L && !isEarlySkip) return
        if (com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.isPodcastTrack(track)) return
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                com.prathyushin.musicgallery.recommendation.ondevice.ListeningEventCollector.record(
                    track = track,
                    playedMs = playedMs,
                    durationMs = durationMs,
                    isCompleted = isCompleted,
                    isEarlySkip = isEarlySkip,
                    recoDao = recoDao,
                    smartQueueDb = smartQueueDb,
                    prevTrackKey = prevTrackKey,
                    isReplay = isReplay,
                    sessionId = sessionId
                )
            }
        }
    }

    fun recordYtClientAlgorithmSignal(
        track: Track,
        playedMs: Long,
        durationMs: Long,
        isCompleted: Boolean,
        isEarlySkip: Boolean,
        prevTrackKey: String? = null,
        isReplay: Boolean = false,
        sessionId: String? = null
    ) {
        recordUnifiedListeningEvent(
            track = track,
            playedMs = playedMs,
            durationMs = durationMs,
            isCompleted = isCompleted,
            isEarlySkip = isEarlySkip,
            prevTrackKey = prevTrackKey,
            isReplay = isReplay,
            sessionId = sessionId
        )
    }

    fun recordRadioEvent(mediaStoreTrackId: Long, eventType: RadioEventType, msPlayed: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val indexed = smartQueueDb.getTrackByMediaStoreId(mediaStoreTrackId) ?: run {
                val fallbackTrack = _tracks.value.firstOrNull { it.id == mediaStoreTrackId }
                    ?: com.prathyushin.musicgallery.playback.UnifiedQueueRepository.state.value.tracks
                        .firstOrNull { it.id == mediaStoreTrackId }
                    ?: return@launch
                val rowId = smartQueueDb.upsertTrackIdentity(
                    contentKey = fallbackTrack.resolvedStableKey(),
                    mediaStoreId = fallbackTrack.id,
                    durationMs = fallbackTrack.durationMs,
                    artist = fallbackTrack.artist,
                    album = fallbackTrack.album
                )
                smartQueueDb.getAllTracks().firstOrNull { it.id == rowId } ?: return@launch
            }
            smartQueueDb.recordPlaybackEvent(indexed.id, eventType, msPlayed)
            if (eventType == RadioEventType.EARLY_SKIP) {
                val allIndexed = smartQueueDb.getAllTracks()
                val embeddings = smartQueueDb.getActiveEmbeddings().second
                RadioQueueRanker.applyEarlySkipPenalty(
                    skippedTrack = indexed,
                    allTracks = allIndexed,
                    embeddings = embeddings,
                    currentPenalties = sessionPenalties
                )
            }
        }
    }

    fun startRadio(seedTrack: Track, limit: Int = 30, onReady: (List<Track>) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            val allScanned = _tracks.value
            val tracksById = allScanned.associateBy { it.id }

            val seedIndexed = smartQueueDb.getTrackByMediaStoreId(seedTrack.id) ?: run {
                val contentKey = ContentFingerprint.computeContentKey(
                    resolver = app.contentResolver,
                    contentUri = seedTrack.contentUri,
                    filePath = seedTrack.filePath,
                    fallbackDurationMs = seedTrack.durationMs
                )
                val rowId = smartQueueDb.upsertTrackIdentity(
                    contentKey = contentKey,
                    mediaStoreId = seedTrack.id,
                    durationMs = seedTrack.durationMs,
                    artist = seedTrack.artist,
                    album = seedTrack.album
                )
                smartQueueDb.getAllTracks().firstOrNull { it.id == rowId }
            }

            val rankedTracks = if (seedIndexed != null) {
                val allIndexed = smartQueueDb.getAllTracks()
                val (activeModelVersion, embeddings) = smartQueueDb.getActiveEmbeddings()
                val events = smartQueueDb.getRecentPlaybackEvents(windowDays = 90)
                val rankedIndexed = RadioQueueRanker.rankRadioQueue(
                    seed = seedIndexed,
                    candidates = allIndexed,
                    embeddings = embeddings,
                    events = events,
                    sessionPenalties = sessionPenalties.toMap(),
                    nowMs = System.currentTimeMillis(),
                    limit = limit,
                    config = sessionStore.loadAlgorithmConfig(),
                    favoriteIds = _favorites.value
                )
                smartQueueDb.recordRecommendationImpressions(
                    trackIds = rankedIndexed.map { it.id },
                    surface = "smart_radio",
                    modelVersion = activeModelVersion
                )
                rankedIndexed.mapNotNull { tracksById[it.mediaStoreId] }
            } else {
                emptyList()
            }

            val queue = if (rankedTracks.isNotEmpty()) {
                listOf(seedTrack) + rankedTracks
            } else {
                listOf(seedTrack) + allScanned.filter { it.id != seedTrack.id }.take(limit)
            }

            withContext(Dispatchers.Main) {
                onReady(queue)
            }
        }
    }


    fun refreshSimilarTracks(seedTrack: Track?, limit: Int = 18) {
        if (seedTrack == null) {
            _similarTracks.value = emptyList()
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val allScanned = _tracks.value
            val tracksById = allScanned.associateBy { it.id }
            val seedIndexed = smartQueueDb.getTrackByMediaStoreId(seedTrack.id)
            val ranked = if (seedIndexed != null) {
                val allIndexed = smartQueueDb.getAllTracks()
                val (activeModelVersion, embeddings) = smartQueueDb.getActiveEmbeddings()
                val events = smartQueueDb.getRecentPlaybackEvents(windowDays = 90)
                val rankedIndexed = RadioQueueRanker.rankRadioQueue(
                    seed = seedIndexed,
                    candidates = allIndexed,
                    embeddings = embeddings,
                    events = events,
                    sessionPenalties = sessionPenalties.toMap(),
                    nowMs = System.currentTimeMillis(),
                    limit = limit,
                    config = sessionStore.loadAlgorithmConfig(),
                    favoriteIds = _favorites.value
                )
                smartQueueDb.recordRecommendationImpressions(
                    trackIds = rankedIndexed.map { it.id },
                    surface = "similar_tracks",
                    modelVersion = activeModelVersion
                )
                rankedIndexed.mapNotNull { tracksById[it.mediaStoreId] }
            } else {
                emptyList()
            }
            _similarTracks.value = ranked.ifEmpty {
                allScanned.filter {
                    it.id != seedTrack.id &&
                        (it.artist.equals(seedTrack.artist, ignoreCase = true) ||
                            it.album.equals(seedTrack.album, ignoreCase = true))
                }.take(limit)
            }
        }
    }


    fun toggleFolderExcluded(folderPath: String) {
        val updated = _excludedFolders.value.toMutableSet()
        if (!updated.add(folderPath)) updated.remove(folderPath)
        sessionStore.setExcludedFolders(updated)
        _excludedFolders.value = updated
        scanLibrary()
    }

    /**
     * Automatically looks up missing artist/album/year metadata online for a single track
     * (for example when it starts playing) and persists the resolved override to SQLite.
     */
    fun enrichTrackMetadataIfMissing(track: Track) {
        if (!TrackMetadataFetcher.needsMetadataEnrichment(track)) return
        viewModelScope.launch(Dispatchers.IO) {
            val match = TrackMetadataFetcher.autoFetchMetadata(track) ?: return@launch
            val merged = TrackMetadataFetcher.mergeMetadata(track, match) ?: return@launch
            db.saveTrackOverride(track.id, merged.title, merged.artist, merged.album, merged.year)
            val updated = _tracks.value.map { t ->
                if (t.id == track.id) {
                    t.copy(
                        title = merged.title,
                        artist = merged.artist,
                        album = merged.album,
                        year = merged.year
                    )
                } else t
            }
            _tracks.value = updated
            runCatching { indicSearchDb.indexTracks(updated) }
            buildGroups(updated)
            refreshUserData(updated)
        }
    }

    private fun autoEnrichMissingArtistsInBackground(scanned: List<Track>, maxPerLaunch: Int = 10) {
        val candidates = scanned.filter { TrackMetadataFetcher.needsMetadataEnrichment(it) }.take(maxPerLaunch)
        if (candidates.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var anyUpdated = false
            for (t in candidates) {
                val match = TrackMetadataFetcher.autoFetchMetadata(t)
                if (match != null) {
                    val merged = TrackMetadataFetcher.mergeMetadata(t, match)
                    if (merged != null) {
                        db.saveTrackOverride(t.id, merged.title, merged.artist, merged.album, merged.year)
                        val updated = _tracks.value.map { existing ->
                            if (existing.id == t.id) {
                                existing.copy(
                                    title = merged.title,
                                    artist = merged.artist,
                                    album = merged.album,
                                    year = merged.year
                                )
                            } else existing
                        }
                        _tracks.value = updated
                        anyUpdated = true
                    }
                }
                delay(350L)
            }
            if (anyUpdated) {
                val latest = _tracks.value
                runCatching { indicSearchDb.indexTracks(latest) }
                buildGroups(latest)
                refreshUserData(latest)
            }
        }
    }

    fun cleanUnknownMetadata(onDone: (Int) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            var fixed = 0
            var onlineLookups = 0
            val maxOnlinePerBatch = 30
            val current = _tracks.value
            for (t in current) {
                if (!TrackMetadataFetcher.needsMetadataEnrichment(t)) continue

                // 1. Fast offline pass: parse "Artist - Title" from filename if present
                val baseName = File(t.filePath).nameWithoutExtension
                    .replace('_', ' ')
                    .replace(Regex("\\s+"), " ")
                    .trim()
                val sepIdx = baseName.indexOf(" - ")
                if (sepIdx > 1 && sepIdx < baseName.length - 3) {
                    val parsedArtist = baseName.substring(0, sepIdx).trim()
                    val parsedTitle = baseName.substring(sepIdx + 3).trim()
                    if (parsedArtist.isNotBlank() && parsedTitle.isNotBlank() && !TrackMetadataFetcher.isUnknownArtist(parsedArtist)) {
                        db.saveTrackOverride(t.id, parsedTitle, parsedArtist, t.album, t.year)
                        fixed++
                        continue
                    }
                }

                // 2. Online pass: search iTunes catalog by song title for artist, album & year
                if (onlineLookups < maxOnlinePerBatch) {
                    onlineLookups++
                    val match = TrackMetadataFetcher.autoFetchMetadata(t, force = true)
                    if (match != null) {
                        val merged = TrackMetadataFetcher.mergeMetadata(t, match)
                        if (merged != null) {
                            db.saveTrackOverride(t.id, merged.title, merged.artist, merged.album, merged.year)
                            fixed++
                        }
                    }
                    delay(350L)
                }
            }
            if (fixed > 0) {
                scanLibrary()
            }
            withContext(Dispatchers.Main) {
                onDone(fixed)
            }
        }
    }

    fun surpriseMeRadio(onReady: (List<Track>) -> Unit) {
        val current = _tracks.value
        if (current.isEmpty()) return
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val targetEnergy = when (hour) {
            in 5..11 -> 0.65f
            in 12..16 -> 0.55f
            in 17..21 -> 0.48f
            else -> 0.30f
        }
        viewModelScope.launch(Dispatchers.IO) {
            val indexedByMediaId = smartQueueDb.getAllTracks().associateBy { it.mediaStoreId }
            val candidates = current
                .sortedBy { t ->
                    val e = indexedByMediaId[t.id]?.energyProxy ?: 0.5f
                    kotlin.math.abs(e - targetEnergy)
                }
                .take(12)
            val seed = candidates.randomOrNull() ?: current.random()
            startRadio(seed, limit = 30, onReady = onReady)
        }
    }

    fun searchTracksUnified(query: String): List<Track> {
        val all = _tracks.value
        if (query.isBlank()) return emptyList()
        val ftsIds = runCatching { indicSearchDb.searchTrackIds(query, 80) }.getOrDefault(emptyList())
        val direct = all.filter {
            it.title.contains(query, ignoreCase = true) ||
                it.artist.contains(query, ignoreCase = true) ||
                it.album.contains(query, ignoreCase = true) ||
                it.folderName.contains(query, ignoreCase = true)
        }
        if (ftsIds.isEmpty()) return direct
        val byId = all.associateBy { it.id }
        return (ftsIds.mapNotNull { byId[it] } + direct).distinctBy { it.id }
    }

    fun refreshAlgorithmMixes() {
        viewModelScope.launch(Dispatchers.IO) {
            val scanned = _tracks.value
            if (scanned.isNotEmpty()) {
                refreshUserData(scanned)
            }
        }
    }

    private fun syncSmartQueueIndex(scanned: List<Track>) {
        val app = getApplication<Application>()
        val resolver = app.contentResolver
        var eligibleCount = 0
        for (track in scanned) {
            if (!TrackFilter.isEligibleTrack(track.durationMs, track.filePath, track.title)) continue
            val contentKey = ContentFingerprint.computeContentKey(
                resolver = resolver,
                contentUri = track.contentUri,
                filePath = track.filePath,
                fallbackDurationMs = track.durationMs
            )
            smartQueueDb.upsertTrackIdentity(
                contentKey = contentKey,
                mediaStoreId = track.id,
                durationMs = track.durationMs,
                artist = track.artist,
                album = track.album
            )
            eligibleCount++
        }
        if (eligibleCount > 0) {
            LibraryIndexWorker.schedule(app)
        }
    }

    fun selectRecapMonth(year: Int, month: Int) {
        _selectedRecapMonth.value = year to month
        viewModelScope.launch(Dispatchers.IO) {
            val byId = sessionStore.loadSavedStreamTracks() + db.getStreamTrackHistory() + _tracks.value.associateBy { it.id }
            val (startMs, endMs) = RecapEngine.monthRangeMs(year, month)
            val events = db.getPlayEventsInRange(startMs, endMs)
            _monthlyRecap.value = RecapEngine.buildMonthlyRecap(year, month, events, byId)
        }
    }

    private fun refreshUserData(scanned: List<Track>) {
        val byId = sessionStore.loadSavedStreamTracks() + db.getStreamTrackHistory() + scanned.associateBy { it.id }
        _favorites.value = db.getFavoriteIds()
        _playlists.value = db.getPlaylists()
        _weeklyStats.value = db.getWeeklyStats(byId)
        _mostPlayed.value = db.getMostPlayedTrackIds().mapNotNull { byId[it] }
            .filterNot { com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.isPodcastTrack(it) }
        _recentlyPlayed.value = db.getRecentlyPlayedTrackIds().mapNotNull { byId[it] }
            .filterNot { com.prathyushin.musicgallery.podcast.PodcastIntelligenceEngine.isPodcastTrack(it) }

        val (yearStart, yearEnd) = RecapEngine.yearRangeMs(currentYear)
        val yearEvents = db.getPlayEventsInRange(yearStart, yearEnd)
        _availableRecapMonths.value = RecapEngine.availableMonths(yearEvents, currentYear, currentMonth)
        val (selYear, selMonth) = _selectedRecapMonth.value
        val monthEvents = if (selYear == currentYear) {
            yearEvents
        } else {
            val (ms, me) = RecapEngine.monthRangeMs(selYear, selMonth)
            db.getPlayEventsInRange(ms, me)
        }
        _monthlyRecap.value = RecapEngine.buildMonthlyRecap(selYear, selMonth, monthEvents, byId)
        val indexedList = smartQueueDb.getAllTracks()
        val indexedByMediaId = indexedList.associateBy { it.mediaStoreId }
        val favIds = _favorites.value

        _streaksAndBadges.value = RecapEngine.computeStreaksAndBadges(db.getAllPlayEvents(), System.currentTimeMillis())
        _duplicateGroups.value = LibraryHygiene.findDuplicateTracks(scanned)

        _yearlyWrap.value = RecapEngine.buildYearlyWrap(
            year = currentYear,
            userName = sessionStore.getUserName(),
            events = yearEvents,
            tracksById = byId,
            indexedTracks = indexedList
        )

        val algoConfig = sessionStore.loadAlgorithmConfig()
        val nowMs = System.currentTimeMillis()
        val hour24 = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        _habitMix.value = VibeRecommendationEngine.buildTimeOfDayHabitMix(
            currentHour24 = hour24,
            tracks = scanned,
            playEvents = yearEvents,
            indexedByMediaId = indexedByMediaId,
            diversityWindow = algoConfig.artistDiversityWindow
        ).takeIf { it.tracks.isNotEmpty() }

        _daylistMix.value = VibeRecommendationEngine.buildDaylistMix(
            tracks = scanned,
            playEvents = yearEvents,
            indexedByMediaId = indexedByMediaId,
            nowMs = nowMs,
            diversityWindow = algoConfig.artistDiversityWindow
        ).takeIf { it.tracks.isNotEmpty() }

        _weeklyDiscoveryDrop.value = WeeklyDiscoveryEngine.buildWeeklyDiscoveryDrop(
            tracks = scanned,
            events = yearEvents,
            favoriteIds = favIds,
            nowMs = nowMs
        )

        _rediscoverMix.value = VibeRecommendationEngine.buildRediscoverMix(
            tracks = scanned,
            playEvents = yearEvents,
            favoriteIds = favIds,
            nowMs = nowMs,
            diversityWindow = algoConfig.artistDiversityWindow
        ).takeIf { it.tracks.isNotEmpty() }

        val embeddings = smartQueueDb.getActiveEmbeddings().second
        _indexedTrackCount.value = indexedList.count { it.energyProxy != null }

        _deepCutsMix.value = VibeRecommendationEngine.buildDeepCutsMix(
            tracks = scanned,
            playEvents = yearEvents,
            favoriteIds = favIds,
            indexedByMediaId = indexedByMediaId,
            diversityWindow = algoConfig.artistDiversityWindow
        ).takeIf { it.tracks.isNotEmpty() }

        _constellationMix.value = VibeRecommendationEngine.buildArtistConstellationMix(
            tracks = scanned,
            playEvents = yearEvents,
            indexedByMediaId = indexedByMediaId,
            embeddings = embeddings,
            diversityWindow = algoConfig.artistDiversityWindow
        ).takeIf { it.tracks.isNotEmpty() }

        _energyFlowMix.value = VibeRecommendationEngine.buildEnergyArcFlow(
            tracks = scanned,
            indexedByMediaId = indexedByMediaId,
            diversityWindow = algoConfig.artistDiversityWindow
        ).takeIf { it.tracks.isNotEmpty() }
    }

    fun refreshWeatherMix(season: ActiveSeason) {
        viewModelScope.launch(Dispatchers.IO) {
            val scanned = _tracks.value
            if (scanned.isEmpty()) {
                _weatherMix.value = null
                return@launch
            }
            val indexedByMediaId = smartQueueDb.getAllTracks().associateBy { it.mediaStoreId }
            val mix = VibeRecommendationEngine.buildWeatherMix(
                season = season,
                tracks = scanned,
                indexedByMediaId = indexedByMediaId,
                favoriteIds = _favorites.value,
                diversityWindow = sessionStore.loadAlgorithmConfig().artistDiversityWindow
            )
            _weatherMix.value = mix.takeIf { it.tracks.isNotEmpty() }
        }
    }

    fun buildMoodMix(mood: MusicMood, onReady: (CuratedMix) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val scanned = _tracks.value
            val indexedByMediaId = smartQueueDb.getAllTracks().associateBy { it.mediaStoreId }
            val radioEvents = smartQueueDb.getRecentPlaybackEvents(windowDays = 90)
            val mix = VibeRecommendationEngine.buildMoodMix(
                mood = mood,
                tracks = scanned,
                indexedByMediaId = indexedByMediaId,
                radioEvents = radioEvents,
                favoriteIds = _favorites.value,
                nowMs = System.currentTimeMillis()
            )
            withContext(Dispatchers.Main) {
                onReady(mix)
            }
        }
    }

    private fun buildGroups(scanned: List<Track>) {
        _recentlyAdded.value = scanned.sortedByDescending { it.dateAdded }.take(15)

        _albums.value = scanned
            .groupBy { it.albumId to it.album }
            .values
            .map { group ->
                val first = group.first()
                AlbumGroup(
                    id = first.albumId,
                    name = first.album,
                    artist = first.artist,
                    artworkUri = first.artworkUri,
                    tracks = group.sortedBy { it.trackNumber }
                )
            }
            .sortedBy { it.name.lowercase() }

        _artists.value = scanned
            .groupBy { it.artist }
            .values
            .map { group ->
                val first = group.first()
                ArtistGroup(
                    name = first.artist,
                    artworkUri = first.artworkUri,
                    albumCount = group.map { it.album }.distinct().size,
                    tracks = group.sortedBy { it.title.lowercase() }
                )
            }
            .sortedBy { it.name.lowercase() }

        _folders.value = scanned
            .filter { it.folderPath.isNotBlank() }
            .groupBy { it.folderPath }
            .values
            .map { group ->
                val first = group.first()
                FolderGroup(
                    path = first.folderPath,
                    name = first.folderName.ifBlank { "Music" },
                    tracks = group.sortedBy { it.title.lowercase() }
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    @Suppress("DEPRECATION")
    private fun queryDeviceAudio(): List<Track> {
        val resolver = getApplication<Application>().contentResolver
        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = mutableListOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.DATA
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            projection += MediaStore.Audio.Media.RELATIVE_PATH
        }

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= ${com.prathyushin.musicgallery.data.LibraryAudioFilter.MIN_TRACK_DURATION_MS}"
        val result = mutableListOf<Track>()

        resolver.query(
            collection,
            projection.toTypedArray(),
            selection,
            null,
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC"
        )?.use { cursor ->
            val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val dateAddedCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val trackCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val yearCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.YEAR)
            val dataCol = cursor.getColumnIndex(MediaStore.Audio.Media.DATA)
            val relPathCol = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                cursor.getColumnIndex(MediaStore.Audio.Media.RELATIVE_PATH)
            } else {
                -1
            }

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idCol)
                val albumId = cursor.getLong(albumIdCol)
                val contentUri = ContentUris.withAppendedId(collection, id).toString()
                val filePath = if (dataCol >= 0) cursor.getString(dataCol).orEmpty() else ""
                val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""

                val folderPath = when {
                    filePath.isNotBlank() -> File(filePath).parent.orEmpty()
                    relPath.isNotBlank() -> relPath.trimEnd('/')
                    else -> "Device"
                }
                val folderName = folderPath.substringAfterLast('/').ifBlank { "Device" }

                val durationMs = cursor.getLong(durationCol)
                if (!com.prathyushin.musicgallery.data.LibraryAudioFilter.isValidOfflineTrack(durationMs, folderPath, filePath)) {
                    continue
                }

                val rawArtist = cursor.getString(artistCol).orEmpty()
                val artist = if (rawArtist.isBlank() || rawArtist == "<unknown>") "Unknown artist" else rawArtist
                val rawAlbum = cursor.getString(albumCol).orEmpty()
                val album = if (rawAlbum.isBlank() || rawAlbum == "<unknown>") "Unknown album" else rawAlbum

                result += Track(
                    id = id,
                    title = cursor.getString(titleCol).orEmpty().ifBlank { "Unknown title" },
                    artist = artist,
                    album = album,
                    durationMs = durationMs,
                    artworkUri = "content://media/external/audio/albumart/$albumId",
                    contentUri = contentUri,
                    albumId = albumId,
                    folderPath = folderPath,
                    folderName = folderName,
                    filePath = filePath,
                    dateAdded = cursor.getLong(dateAddedCol),
                    trackNumber = cursor.getInt(trackCol),
                    year = cursor.getInt(yearCol)
                )
            }
        }
        return result
    }
}
