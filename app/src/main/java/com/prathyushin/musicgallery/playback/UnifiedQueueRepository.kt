package com.prathyushin.musicgallery.playback

import android.content.Context
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

/**
 * Distinguishes user-initiated queue items from algorithm-recommended tail items
 * so manual queue edits never collide with automatic recommendation refills or reranks.
 */
enum class QueueOrigin {
    SEED,
    MANUAL,
    AUTO_RECOMMENDED,
    CONTEXT
}

data class QueueEntry(
    val track: Track,
    val origin: QueueOrigin,
    val addedAtMs: Long = System.currentTimeMillis()
) {
    val stableKey: String
        get() = track.resolvedStableKey()
}

data class UnifiedQueueState(
    val entries: List<QueueEntry> = emptyList(),
    val activeIndex: Int = -1,
    val queueGeneration: Long = 0L,
    val activeRoute: PlaybackRoute = PlaybackRoute.MEDIA3_NATIVE
) {
    val tracks: List<Track>
        get() = entries.map { it.track }

    val currentEntry: QueueEntry?
        get() = entries.getOrNull(activeIndex)

    val currentTrack: Track?
        get() = currentEntry?.track

    val upcomingCount: Int
        get() = if (activeIndex < 0) 0 else (entries.size - 1 - activeIndex).coerceAtLeast(0)

    val isEmpty: Boolean
        get() = entries.isEmpty()
}

/**
 * Single authoritative queue repository across Media3, Native YT Client, and Web Sandbox.
 *
 * Enforces:
 * - Monotonic `queueGeneration` tokens so delayed async candidate fetches never overwrite or
 *   pollute a newer user-selected queue.
 * - Separation of `MANUAL` queue items (Play Next / Add to Queue) from `AUTO_RECOMMENDED` tail
 *   items so `rerankAutoTail` never disturbs manual picks or the currently playing track.
 * - Full serialized track metadata persistence so unfavorited online tracks (`id < 0`) survive
 *   process restarts and MediaSession playback resumption.
 */
object UnifiedQueueRepository {
    private const val PREFS_NAME = "music_gallery_unified_queue_v1"
    private const val KEY_QUEUE_JSON = "unified_queue_snapshot"
    private const val MAX_PERSISTED_ENTRIES = 120

    private val generationCounter = AtomicLong(0L)
    private val _state = MutableStateFlow(UnifiedQueueState())
    val state: StateFlow<UnifiedQueueState> = _state.asStateFlow()

    private val undoStack = QueueUndoStack(maxDepth = 5)
    private val _canUndoQueue = MutableStateFlow(false)
    val canUndoQueue: StateFlow<Boolean> = _canUndoQueue.asStateFlow()
    private val _undoReason = MutableStateFlow<String?>(null)
    val undoReason: StateFlow<String?> = _undoReason.asStateFlow()

    private fun pushUndoSnapshot(prev: UnifiedQueueState, reason: String) {
        if (prev.entries.isEmpty()) return
        undoStack.push(QueueUndoSnapshot(entries = prev.entries.toList(), activeIndex = prev.activeIndex, reason = reason))
        _canUndoQueue.value = undoStack.canUndo()
        _undoReason.value = undoStack.peekReason()
    }

    @Synchronized
    fun clearUndoHistory() {
        undoStack.clear()
        _canUndoQueue.value = false
        _undoReason.value = null
    }

    val currentGeneration: Long
        get() = _state.value.queueGeneration

    @Volatile
    private var persistenceContext: Context? = null

    fun attachContext(context: Context) {
        persistenceContext = context.applicationContext
    }

    /**
     * Atomically replaces the authoritative queue and returns the new `queueGeneration` token.
     * Any in-flight async candidate refill referencing an older generation will be rejected.
     */
    @Synchronized
    fun setQueue(
        tracks: List<Track>,
        activeIndex: Int = 0,
        route: PlaybackRoute = _state.value.activeRoute,
        seedOrigin: QueueOrigin = QueueOrigin.SEED,
        upcomingOrigin: QueueOrigin = QueueOrigin.CONTEXT
    ): Long {
        if (tracks.isEmpty()) return _state.value.queueGeneration
        val prevState = _state.value
        if (prevState.entries.size >= 2) {
            pushUndoSnapshot(prevState, "Replaced queue")
        }
        val deduped = LinkedHashMap<String, Track>(tracks.size)
        tracks.forEach { t ->
            deduped.putIfAbsent(t.resolvedStableKey(), t)
        }
        val cleanTracks = deduped.values.toList()
        val requestedKey = tracks.getOrNull(activeIndex)?.resolvedStableKey()
        val resolvedIndex = if (requestedKey != null) {
            cleanTracks.indexOfFirst { it.resolvedStableKey() == requestedKey }.coerceAtLeast(0)
        } else {
            activeIndex.coerceIn(0, cleanTracks.lastIndex)
        }
        val now = System.currentTimeMillis()
        val entries = cleanTracks.mapIndexed { idx, track ->
            QueueEntry(
                track = track,
                origin = if (idx == resolvedIndex) seedOrigin else upcomingOrigin,
                addedAtMs = now
            )
        }
        val nextGen = generationCounter.incrementAndGet()
        val updated = UnifiedQueueState(
            entries = entries,
            activeIndex = resolvedIndex,
            queueGeneration = nextGen,
            activeRoute = route
        )
        _state.value = updated
        publishCoordinatorTransition(updated)
        persistSnapshot(updated)
        return nextGen
    }

    /**
     * Replaces the active seed/context queue on a source switch while preserving any
     * upcoming [QueueOrigin.MANUAL] entries immediately after the new active track.
     */
    @Synchronized
    fun setQueuePreservingManual(
        tracks: List<Track>,
        activeIndex: Int = 0,
        route: PlaybackRoute = _state.value.activeRoute,
        seedOrigin: QueueOrigin = QueueOrigin.SEED,
        upcomingOrigin: QueueOrigin = QueueOrigin.CONTEXT
    ): Long {
        if (tracks.isEmpty()) return _state.value.queueGeneration
        val prev = _state.value
        val preservedManual = if (prev.activeIndex >= 0) {
            prev.entries.drop(prev.activeIndex + 1).filter { it.origin == QueueOrigin.MANUAL }
        } else {
            prev.entries.filter { it.origin == QueueOrigin.MANUAL }
        }
        val deduped = LinkedHashMap<String, Track>(tracks.size)
        tracks.forEach { t -> deduped.putIfAbsent(t.resolvedStableKey(), t) }
        val cleanTracks = deduped.values.toList()
        val requestedKey = tracks.getOrNull(activeIndex)?.resolvedStableKey()
        val resolvedIndex = if (requestedKey != null) {
            cleanTracks.indexOfFirst { it.resolvedStableKey() == requestedKey }.coerceAtLeast(0)
        } else {
            activeIndex.coerceIn(0, cleanTracks.lastIndex)
        }
        val now = System.currentTimeMillis()
        val baseEntries = cleanTracks.mapIndexed { idx, track ->
            QueueEntry(
                track = track,
                origin = if (idx == resolvedIndex) seedOrigin else upcomingOrigin,
                addedAtMs = now
            )
        }
        val existingKeys = baseEntries.map { it.stableKey }.toHashSet()
        val manualToInsert = preservedManual.filter { existingKeys.add(it.stableKey) }
        val mergedEntries = buildList(baseEntries.size + manualToInsert.size) {
            addAll(baseEntries.take(resolvedIndex + 1))
            addAll(manualToInsert)
            addAll(baseEntries.drop(resolvedIndex + 1))
        }
        val nextGen = generationCounter.incrementAndGet()
        val updated = UnifiedQueueState(
            entries = mergedEntries,
            activeIndex = resolvedIndex,
            queueGeneration = nextGen,
            activeRoute = route
        )
        _state.value = updated
        publishCoordinatorTransition(updated)
        persistSnapshot(updated)
        return nextGen
    }

    /**
     * Appends algorithm-recommended candidates only if [expectedGeneration] still matches the
     * authoritative queue generation. Returns the exact tracks actually added (deduplicated).
     */
    @Synchronized
    fun appendRecommended(
        tracks: List<Track>,
        expectedGeneration: Long
    ): List<Track> {
        val current = _state.value
        if (expectedGeneration != current.queueGeneration) return emptyList()
        if (tracks.isEmpty()) return emptyList()

        val existingKeys = current.entries.map { it.stableKey }.toHashSet()
        val existingIds = current.entries.map { it.track.id }.toHashSet()
        val now = System.currentTimeMillis()
        val toAdd = ArrayList<QueueEntry>(tracks.size)
        for (track in tracks) {
            val key = track.resolvedStableKey()
            if (key in existingKeys || track.id in existingIds) continue
            existingKeys += key
            existingIds += track.id
            toAdd += QueueEntry(track = track, origin = QueueOrigin.AUTO_RECOMMENDED, addedAtMs = now)
        }
        if (toAdd.isEmpty()) return emptyList()

        val updated = current.copy(entries = current.entries + toAdd)
        _state.value = updated
        persistSnapshot(updated)
        return toAdd.map { it.track }
    }

    /**
     * Replaces only the auto-recommended/context tail after [activeIndex] when live related
     * tracks arrive, keeping the currently playing track and all [QueueOrigin.MANUAL] picks intact.
     */
    @Synchronized
    fun replaceAutoTailPreservingManual(
        upcomingTracks: List<Track>,
        expectedGeneration: Long
    ): Int {
        val current = _state.value
        if (expectedGeneration != current.queueGeneration) return 0
        if (current.activeIndex < 0 || upcomingTracks.isEmpty()) return 0

        val playedAndActive = current.entries.take(current.activeIndex + 1)
        val manualUpcoming = current.entries.drop(current.activeIndex + 1)
            .filter { it.origin == QueueOrigin.MANUAL }
        val kept = playedAndActive + manualUpcoming
        val existingKeys = kept.map { it.stableKey }.toHashSet()
        val existingIds = kept.map { it.track.id }.toHashSet()
        val now = System.currentTimeMillis()
        val newAuto = ArrayList<QueueEntry>(upcomingTracks.size)
        for (t in upcomingTracks) {
            val k = t.resolvedStableKey()
            if (k in existingKeys || t.id in existingIds) continue
            existingKeys += k
            existingIds += t.id
            newAuto += QueueEntry(track = t, origin = QueueOrigin.AUTO_RECOMMENDED, addedAtMs = now)
        }
        if (newAuto.isEmpty()) return 0
        val updated = current.copy(entries = kept + newAuto)
        _state.value = updated
        persistSnapshot(updated)
        return newAuto.size
    }

    /**
     * Inserts a user-requested track immediately after the active track as [QueueOrigin.MANUAL].
     */
    @Synchronized
    fun playNext(track: Track): Int {
        val current = _state.value
        val insertIdx = if (current.entries.isEmpty()) 0 else (current.activeIndex + 1).coerceIn(0, current.entries.size)
        val mutable = current.entries.toMutableList()
        mutable.add(insertIdx, QueueEntry(track = track, origin = QueueOrigin.MANUAL))
        val newActive = if (current.activeIndex < 0) 0 else current.activeIndex
        val updated = current.copy(entries = mutable, activeIndex = newActive)
        _state.value = updated
        persistSnapshot(updated)
        return insertIdx
    }

    /**
     * Appends a user-requested track right after any existing [QueueOrigin.MANUAL] items and
     * ahead of [QueueOrigin.AUTO_RECOMMENDED] tail tracks so manual picks play before auto-fill.
     */
    @Synchronized
    fun addToQueue(track: Track): Int {
        val current = _state.value
        val mutable = current.entries.toMutableList()
        val firstAutoAfterActive = if (current.activeIndex >= 0) {
            ((current.activeIndex + 1) until mutable.size).firstOrNull {
                mutable[it].origin == QueueOrigin.AUTO_RECOMMENDED
            }
        } else {
            null
        }
        val insertIdx = firstAutoAfterActive ?: mutable.size
        mutable.add(insertIdx, QueueEntry(track = track, origin = QueueOrigin.MANUAL))
        val newActive = if (current.activeIndex < 0) 0 else current.activeIndex
        val updated = current.copy(entries = mutable, activeIndex = newActive)
        _state.value = updated
        persistSnapshot(updated)
        return insertIdx
    }

    /**
     * Reorders ONLY [QueueOrigin.AUTO_RECOMMENDED] entries beyond `activeIndex + 1`, keeping
     * the currently playing track, immediate next track, and all [QueueOrigin.MANUAL] entries intact.
     */
    @Synchronized
    fun rerankAutoTail(
        rankedOrder: List<Track>,
        expectedGeneration: Long
    ): Boolean {
        val current = _state.value
        if (expectedGeneration != current.queueGeneration) return false
        if (current.activeIndex < 0 || current.entries.size <= current.activeIndex + 2) return false

        val protectedEnd = (current.activeIndex + 2).coerceAtMost(current.entries.size)
        val head = current.entries.take(protectedEnd)
        val tail = current.entries.drop(protectedEnd)

        val manualTail = tail.filter { it.origin != QueueOrigin.AUTO_RECOMMENDED }
        val autoTail = tail.filter { it.origin == QueueOrigin.AUTO_RECOMMENDED }
        if (autoTail.size <= 1) return false

        val autoByKey = autoTail.associateBy { it.stableKey }
        val reorderedAuto = ArrayList<QueueEntry>(autoTail.size)
        val usedKeys = HashSet<String>(autoTail.size)
        for (t in rankedOrder) {
            val k = t.resolvedStableKey()
            val entry = autoByKey[k]
            if (entry != null && usedKeys.add(k)) {
                reorderedAuto += entry
            }
        }
        for (entry in autoTail) {
            if (usedKeys.add(entry.stableKey)) {
                reorderedAuto += entry
            }
        }

        val updated = current.copy(entries = head + manualTail + reorderedAuto)
        _state.value = updated
        persistSnapshot(updated)
        return true
    }

    @Synchronized
    fun moveItem(fromIndex: Int, toIndex: Int): Boolean {
        val current = _state.value
        if (fromIndex !in current.entries.indices || toIndex !in current.entries.indices || fromIndex == toIndex) {
            return false
        }
        val mutable = current.entries.toMutableList()
        val moved = mutable.removeAt(fromIndex)
        mutable.add(toIndex, moved.copy(origin = QueueOrigin.MANUAL))
        val active = current.activeIndex
        val newActive = when {
            active == fromIndex -> toIndex
            fromIndex < active && toIndex >= active -> active - 1
            fromIndex > active && toIndex <= active -> active + 1
            else -> active
        }
        val updated = current.copy(entries = mutable, activeIndex = newActive)
        _state.value = updated
        persistSnapshot(updated)
        return true
    }

    @Synchronized
    fun removeItem(index: Int): Boolean {
        val current = _state.value
        if (index !in current.entries.indices || current.entries.size <= 1) return false
        pushUndoSnapshot(current, "Removed track")
        val mutable = current.entries.toMutableList()
        mutable.removeAt(index)
        val newActive = when {
            index < current.activeIndex -> (current.activeIndex - 1).coerceAtLeast(0)
            index == current.activeIndex -> current.activeIndex.coerceAtMost(mutable.lastIndex)
            else -> current.activeIndex
        }
        val updated = current.copy(entries = mutable, activeIndex = newActive)
        _state.value = updated
        persistSnapshot(updated)
        return true
    }

    @Synchronized
    fun clearUpcoming(): Boolean {
        val current = _state.value
        if (current.activeIndex < 0 || current.entries.size <= current.activeIndex + 1) return false
        pushUndoSnapshot(current, "Cleared upcoming")
        val kept = current.entries.take(current.activeIndex + 1)
        val updated = current.copy(entries = kept)
        _state.value = updated
        persistSnapshot(updated)
        return true
    }

    /**
     * Removes duplicate tracks from the queue (by ID, stableKey, or normalized title+artist)
     * while keeping the currently playing track untouched and saving an undo snapshot first.
     * Returns the number of removed duplicate entries.
     */
    @Synchronized
    fun deduplicateQueue(): Int {
        val current = _state.value
        val dupIndices = QueueHealthHelper.findDuplicateIndices(current.tracks, current.activeIndex)
        if (dupIndices.isEmpty()) return 0
        pushUndoSnapshot(current, "Removed duplicates")
        val dupSet = dupIndices.toHashSet()
        val kept = ArrayList<QueueEntry>(current.entries.size - dupSet.size)
        var newActive = current.activeIndex
        current.entries.forEachIndexed { idx, entry ->
            if (idx in dupSet) {
                if (idx < current.activeIndex) newActive--
            } else {
                kept.add(entry)
            }
        }
        val updated = current.copy(
            entries = kept,
            activeIndex = newActive.coerceIn(0, (kept.size - 1).coerceAtLeast(0))
        )
        _state.value = updated
        persistSnapshot(updated)
        return dupSet.size
    }

    /**
     * Restores the most recent queue snapshot (e.g., after an accidental Clear Upcoming,
     * Remove Track, Deduplicate, or Queue Replace). Returns the restored state or null.
     */
    @Synchronized
    fun undoLastChange(): UnifiedQueueState? {
        val snap = undoStack.pop() ?: return null
        _canUndoQueue.value = undoStack.canUndo()
        _undoReason.value = undoStack.peekReason()
        val nextGen = generationCounter.incrementAndGet()
        val restored = _state.value.copy(
            entries = snap.entries,
            activeIndex = snap.activeIndex.coerceIn(0, (snap.entries.size - 1).coerceAtLeast(0)),
            queueGeneration = nextGen
        )
        _state.value = restored
        publishCoordinatorTransition(restored)
        persistSnapshot(restored)
        return restored
    }

    @Synchronized
    fun selectIndex(index: Int): QueueEntry? {
        val current = _state.value
        if (index !in current.entries.indices) return null
        val updated = current.copy(activeIndex = index)
        _state.value = updated
        persistSnapshot(updated)
        return updated.currentEntry
    }

    @Synchronized
    fun stepNext(wrapAround: Boolean = false): QueueEntry? {
        val current = _state.value
        if (current.entries.isEmpty()) return null
        val nextIdx = when {
            current.activeIndex + 1 < current.entries.size -> current.activeIndex + 1
            wrapAround -> 0
            else -> return null
        }
        return selectIndex(nextIdx)
    }

    @Synchronized
    fun stepPrevious(wrapAround: Boolean = false): QueueEntry? {
        val current = _state.value
        if (current.entries.isEmpty()) return null
        val prevIdx = when {
            current.activeIndex > 0 -> current.activeIndex - 1
            wrapAround -> current.entries.lastIndex
            else -> return null
        }
        return selectIndex(prevIdx)
    }

    @Synchronized
    fun syncActiveTrackFromEngine(trackId: Long?, stableKey: String? = null, route: PlaybackRoute? = null) {
        val current = _state.value
        if (current.entries.isEmpty()) return
        val idx = current.entries.indexOfFirst { entry ->
            (!stableKey.isNullOrBlank() && entry.stableKey == stableKey) ||
                (trackId != null && entry.track.id == trackId)
        }
        if (idx >= 0 && (idx != current.activeIndex || (route != null && route != current.activeRoute))) {
            val updated = current.copy(
                activeIndex = idx,
                activeRoute = route ?: current.activeRoute
            )
            _state.value = updated
            persistSnapshot(updated)
        }
    }

    fun serializeState(state: UnifiedQueueState = _state.value): String {
        val root = JSONObject()
        root.put("activeIndex", state.activeIndex)
        root.put("activeRoute", state.activeRoute.name)
        val arr = JSONArray()
        state.entries.take(MAX_PERSISTED_ENTRIES).forEach { entry ->
            val t = entry.track
            val obj = JSONObject()
            obj.put("origin", entry.origin.name)
            obj.put("addedAtMs", entry.addedAtMs)
            obj.put("id", t.id)
            obj.put("title", t.title)
            obj.put("artist", t.artist)
            obj.put("album", t.album)
            obj.put("durationMs", t.durationMs)
            obj.put("artworkUri", t.artworkUri ?: "")
            obj.put("contentUri", t.contentUri ?: "")
            obj.put("albumId", t.albumId)
            obj.put("filePath", t.filePath)
            obj.put("stableTrackKey", t.resolvedStableKey())
            obj.put("isRemoteStream", t.isRemoteStream)
            when (val src = t.source) {
                is TrackSource.OpenCatalog -> {
                    obj.put("srcType", "OPEN_CATALOG")
                    obj.put("srcProvider", src.providerId)
                    obj.put("srcRemoteId", src.remoteItemId)
                }
                is TrackSource.SelfHosted -> {
                    obj.put("srcType", "SELF_HOSTED")
                    obj.put("srcServerId", src.serverId)
                    obj.put("srcProtocol", src.protocol)
                    obj.put("srcRemoteId", src.remoteItemId)
                }
                is TrackSource.PluginStream -> {
                    obj.put("srcType", "PLUGIN")
                    obj.put("srcProvider", src.pluginId)
                    obj.put("srcRemoteId", src.remoteItemId)
                }
                else -> Unit
            }
            arr.put(obj)
        }
        root.put("entries", arr)
        return root.toString()
    }

    fun deserializeState(rawJson: String): UnifiedQueueState? {
        if (rawJson.isBlank()) return null
        return runCatching {
            val root = JSONObject(rawJson)
            val arr = root.optJSONArray("entries") ?: return null
            val entries = ArrayList<QueueEntry>(arr.length())
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val origin = runCatching {
                    QueueOrigin.valueOf(obj.optString("origin", QueueOrigin.CONTEXT.name))
                }.getOrDefault(QueueOrigin.CONTEXT)
                val src: TrackSource? = when (obj.optString("srcType")) {
                    "OPEN_CATALOG" -> TrackSource.OpenCatalog(
                        providerId = obj.optString("srcProvider", "AUDIUS"),
                        remoteItemId = obj.optString("srcRemoteId", obj.optLong("id").toString())
                    )
                    "SELF_HOSTED" -> TrackSource.SelfHosted(
                        serverId = obj.optString("srcServerId", ""),
                        protocol = obj.optString("srcProtocol", "OPENSUBSONIC"),
                        remoteItemId = obj.optString("srcRemoteId", "")
                    )
                    "PLUGIN" -> TrackSource.PluginStream(
                        pluginId = obj.optString("srcProvider", ""),
                        remoteItemId = obj.optString("srcRemoteId", "")
                    )
                    else -> null
                }
                val track = Track(
                    id = obj.optLong("id"),
                    title = obj.optString("title", "Unknown Track"),
                    artist = obj.optString("artist", "Unknown Artist"),
                    album = obj.optString("album", ""),
                    durationMs = obj.optLong("durationMs", 0L),
                    artworkUri = obj.optString("artworkUri").takeIf { it.isNotBlank() },
                    contentUri = obj.optString("contentUri").takeIf { it.isNotBlank() },
                    albumId = obj.optLong("albumId", 0L),
                    filePath = obj.optString("filePath", ""),
                    source = src,
                    stableTrackKey = obj.optString("stableTrackKey", "")
                )
                entries += QueueEntry(
                    track = track,
                    origin = origin,
                    addedAtMs = obj.optLong("addedAtMs", 0L)
                )
            }
            if (entries.isEmpty()) return null
            val activeIdx = root.optInt("activeIndex", 0).coerceIn(0, entries.lastIndex)
            val route = runCatching {
                PlaybackRoute.valueOf(root.optString("activeRoute", PlaybackRoute.MEDIA3_NATIVE.name))
            }.getOrDefault(PlaybackRoute.MEDIA3_NATIVE)
            UnifiedQueueState(
                entries = entries,
                activeIndex = activeIdx,
                queueGeneration = generationCounter.incrementAndGet(),
                activeRoute = route
            )
        }.getOrNull()
    }

    @Synchronized
    fun restorePersistedQueue(context: Context? = persistenceContext): UnifiedQueueState? {
        val ctx = context?.applicationContext ?: return null
        val raw = runCatching {
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getString(KEY_QUEUE_JSON, null)
        }.getOrNull() ?: return null
        val restored = deserializeState(raw) ?: return null
        if (_state.value.isEmpty) {
            _state.value = restored
        }
        return restored
    }

    private fun persistSnapshot(state: UnifiedQueueState) {
        val ctx = persistenceContext ?: return
        runCatching {
            val serialized = serializeState(state)
            ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_QUEUE_JSON, serialized)
                .apply()
        }
    }

    private fun publishCoordinatorTransition(state: UnifiedQueueState) {
        val track = state.currentTrack ?: return
        val identity = TrackIdentity(
            sourceId = track.resolvedSource().sourceType.lowercase(),
            remoteId = track.resolvedStableKey()
        )
        val caps = when (state.activeRoute) {
            PlaybackRoute.MEDIA3_NATIVE -> PlaybackCapabilities.MEDIA3_DEFAULT
            PlaybackRoute.YOUTUBE_VISIBLE_PLAYER -> PlaybackCapabilities.YOUTUBE_VISIBLE_DEFAULT.copy(canQueue = true)
            PlaybackRoute.EXTERNAL_APP -> PlaybackCapabilities.EXTERNAL_HANDOFF_DEFAULT
        }
        UnifiedPlaybackCoordinator.beginRouteTransition(
            route = state.activeRoute,
            identity = identity,
            capabilities = caps
        )
    }

    @Synchronized
    internal fun resetForTesting() {
        generationCounter.set(0L)
        _state.value = UnifiedQueueState()
        persistenceContext = null
    }
}
