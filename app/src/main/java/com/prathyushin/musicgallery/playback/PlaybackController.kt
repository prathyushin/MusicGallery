package com.prathyushin.musicgallery.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Bundle
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import com.prathyushin.musicgallery.model.TrackSource
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.prathyushin.musicgallery.data.LongTrackBookmarkStore
import com.prathyushin.musicgallery.model.PodcastEpisode
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.Executors

enum class ShuffleMode {
    OFF,
    SHUFFLE,
    SMART_SHUFFLE
}

class PlaybackController(
    context: Context,
    private val onTrackStarted: (Long) -> Unit = {},
    private val onListeningFlushed: (ListeningFlush) -> Unit = {}
) {
    private val listeningTracker = ListeningTimeTracker()
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val appContext = context.applicationContext

    private val controllerFuture = MediaController.Builder(
        appContext,
        SessionToken(appContext, ComponentName(appContext, MusicPlaybackService::class.java))
    ).buildAsync()

    @Volatile private var controller: MediaController? = null
    @Volatile private var released = false
    private val pendingCommands = ArrayDeque<() -> Unit>()

    private var tickerJob: Job? = null
    private var sleepTimerJob: Job? = null
    var onSleepTimerExpired: (() -> Unit)? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _currentMediaId = MutableStateFlow<String?>(null)
    val currentMediaId: StateFlow<String?> = _currentMediaId.asStateFlow()

    private val _buffering = MutableStateFlow(false)
    val buffering: StateFlow<Boolean> = _buffering.asStateFlow()

    private val _shuffleEnabled = MutableStateFlow(false)
    val shuffleEnabled: StateFlow<Boolean> = _shuffleEnabled.asStateFlow()

    private val _shuffleMode = MutableStateFlow(ShuffleMode.OFF)
    val shuffleMode: StateFlow<ShuffleMode> = _shuffleMode.asStateFlow()

    private val _sleepSongsRemaining = MutableStateFlow<Int?>(null)
    val sleepSongsRemaining: StateFlow<Int?> = _sleepSongsRemaining.asStateFlow()

    private val _repeatMode = MutableStateFlow(Player.REPEAT_MODE_OFF)
    val repeatMode: StateFlow<Int> = _repeatMode.asStateFlow()

    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private val _durationMs = MutableStateFlow(0L)
    val durationMs: StateFlow<Long> = _durationMs.asStateFlow()

    private val _playbackSpeed = MutableStateFlow(1.0f)
    val playbackSpeed: StateFlow<Float> = _playbackSpeed.asStateFlow()

    private val _playbackPitch = MutableStateFlow(1.0f)
    val playbackPitch: StateFlow<Float> = _playbackPitch.asStateFlow()

    private val _abLoop = MutableStateFlow<Pair<Long?, Long?>>(null to null)
    val abLoop: StateFlow<Pair<Long?, Long?>> = _abLoop.asStateFlow()

    private val _queueMediaIds = MutableStateFlow<List<String>>(emptyList())
    val queueMediaIds: StateFlow<List<String>> = _queueMediaIds.asStateFlow()

    private val _currentQueueIndex = MutableStateFlow(-1)
    val currentQueueIndex: StateFlow<Int> = _currentQueueIndex.asStateFlow()

    private val _sleepTimerRemainingMs = MutableStateFlow<Long?>(null)
    val sleepTimerRemainingMs: StateFlow<Long?> = _sleepTimerRemainingMs.asStateFlow()

    private val _audioEffects = MutableStateFlow(
        AudioEffectsState(
            bands = listOf(60, 230, 910, 3600, 14000).mapIndexed { i, hz -> EqBandState(i, hz, 0) }
        )
    )
    val audioEffects: StateFlow<AudioEffectsState> = _audioEffects.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            val activeId = controller?.currentMediaItem?.mediaId?.toLongOrNull()
            val activeDur = controller?.duration?.takeIf { it > 0L } ?: _durationMs.value
            val now = android.os.SystemClock.elapsedRealtime()
            listeningTracker.onPlaybackStateChanged(activeId, activeDur, isPlaying, now)?.let(onListeningFlushed)
            if (!isPlaying) {
                listeningTracker.flush(now)?.let(onListeningFlushed)
                saveCurrentLongTrackBookmark()
            }
            if (isPlaying) startPositionTicker() else stopPositionTicker()
            syncSnapshot()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _buffering.value = playbackState == Player.STATE_BUFFERING
            syncSnapshot()
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _currentMediaId.value = mediaItem?.mediaId
            _abLoop.value = null to null
            val remainingSongs = _sleepSongsRemaining.value
            if (remainingSongs != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO) {
                val nextCount = remainingSongs - 1
                if (nextCount <= 0) {
                    _sleepSongsRemaining.value = null
                    controller?.pause()
                } else {
                    _sleepSongsRemaining.value = nextCount
                }
            }
            syncSnapshot()
            val nextId = mediaItem?.mediaId?.toLongOrNull()
            val nextDur = controller?.duration?.takeIf { it > 0L } ?: 0L
            val isCurrentlyPlaying = controller?.isPlaying == true
            val now = android.os.SystemClock.elapsedRealtime()
            listeningTracker.onPlaybackStateChanged(nextId, nextDur, isCurrentlyPlaying, now)?.let(onListeningFlushed)
            nextId?.let(onTrackStarted)
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            _shuffleEnabled.value = shuffleModeEnabled
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _repeatMode.value = repeatMode
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            syncQueue()
        }
    }

    init {
        controllerFuture.addListener({
            if (released) return@addListener
            try {
                val connectedController = controllerFuture.get()
                controller = connectedController
                mainHandler.post {
                    if (released) return@post
                    connectedController.addListener(listener)
                    _connected.value = true
                    _isPlaying.value = connectedController.isPlaying
                    _currentMediaId.value = connectedController.currentMediaItem?.mediaId
                    _shuffleEnabled.value = connectedController.shuffleModeEnabled
                    _repeatMode.value = connectedController.repeatMode
                    _playbackSpeed.value = connectedController.playbackParameters.speed
                    syncQueue()
                    syncSnapshot()
                    if (connectedController.isPlaying) startPositionTicker()
                    flushPending()
                }
            } catch (_: Exception) {
                _connected.value = false
            }
        }, executor)
    }

    private fun startPositionTicker() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive && !released) {
                listeningTracker.onTick(android.os.SystemClock.elapsedRealtime())
                syncSnapshot()
                delay(400L)
            }
        }
    }

    fun flushListeningTime() {
        listeningTracker.flush(android.os.SystemClock.elapsedRealtime())?.let(onListeningFlushed)
    }

    private fun stopPositionTicker() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private fun syncSnapshot() {
        val active = controller ?: return
        val pos = active.currentPosition.coerceAtLeast(0L)
        _positionMs.value = pos
        val (loopA, loopB) = _abLoop.value
        if (loopA != null && loopB != null && loopB > loopA && pos >= loopB && active.isPlaying) {
            active.seekTo(loopA)
            _positionMs.value = loopA
        }
        val dur = active.duration
        if (dur > 0L) _durationMs.value = dur
        _currentQueueIndex.value = active.currentMediaItemIndex
    }

    private fun syncQueue() {
        val active = controller ?: return
        val ids = buildList(active.mediaItemCount) {
            for (i in 0 until active.mediaItemCount) {
                add(active.getMediaItemAt(i).mediaId)
            }
        }
        _queueMediaIds.value = ids
        _currentQueueIndex.value = active.currentMediaItemIndex
    }

    private fun toMediaItem(track: Track): MediaItem {
        val rawUri = track.contentUri.orEmpty()
        val isRemote = track.isRemoteStream ||
            rawUri.startsWith("http", ignoreCase = true) ||
            rawUri.startsWith("mg-stream://", ignoreCase = true) ||
            rawUri.startsWith("mg://", ignoreCase = true)
        val isHls = rawUri.contains(".m3u8", ignoreCase = true) ||
            rawUri.startsWith("mg-stream://soundcloud/", ignoreCase = true) ||
            rawUri.startsWith("mg://soundcloud/", ignoreCase = true)
        val resolvedSource = track.resolvedSource()
        val extras = Bundle().apply {
            putString("mg_stable_track_key", track.resolvedStableKey())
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
            track.serverLoudnessDb?.let { putFloat("mg_server_loudness_db", it) }
        }

        val builder = MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(track.contentUri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .setArtworkUri(
                        if (isRemote) {
                            track.artworkUri?.let(Uri::parse)
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && !track.contentUri.isNullOrBlank()) {
                            Uri.parse(track.contentUri)
                        } else {
                            track.artworkUri?.let(Uri::parse)
                        }
                    )
                    .setExtras(extras)
                    .build()
            )
        if (isRemote) {
            builder.setCustomCacheKey(track.resolvedStableKey())
        }
        if (isHls) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return builder.build()
    }

    private fun enqueueOrRun(command: () -> Unit) {
        if (released) return
        val active = controller
        if (active != null && _connected.value) {
            mainHandler.post {
                if (!released) command()
            }
        } else {
            synchronized(pendingCommands) {
                pendingCommands.addLast(command)
            }
        }
    }

    private fun flushPending() {
        val commands = synchronized(pendingCommands) {
            val copy = pendingCommands.toList()
            pendingCommands.clear()
            copy
        }
        commands.forEach { command ->
            mainHandler.post {
                if (!released) command()
            }
        }
    }

    fun restoreQueuePaused(
        tracks: List<Track>,
        index: Int,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int
    ) {
        if (tracks.isEmpty() || index !in tracks.indices) return
        enqueueOrRun {
            controller?.apply {
                if (mediaItemCount > 0) return@apply
                setMediaItems(tracks.map(::toMediaItem), index, positionMs.coerceAtLeast(0L))
                this.shuffleModeEnabled = shuffleEnabled
                this.repeatMode = repeatMode
                prepare()
                pause()
                syncQueue()
                syncSnapshot()
            }
        }
    }

    private fun saveCurrentLongTrackBookmark() {
        val active = controller ?: return
        val mediaId = active.currentMediaItem?.mediaId ?: return
        val dur = active.duration
        val pos = active.currentPosition
        if (LongTrackBookmarkStore.isLongTrack(dur)) {
            LongTrackBookmarkStore.savePositionIfLong(appContext, mediaId, pos, dur)
        }
    }

    fun playQueue(tracks: List<Track>, index: Int) {
        if (tracks.isEmpty() || index !in tracks.indices) return
        val target = tracks[index]
        val startPosMs = LongTrackBookmarkStore.getBookmarkMs(
            context = appContext,
            trackKey = target.id.toString(),
            durationMs = target.durationMs
        )
        enqueueOrRun {
            saveCurrentLongTrackBookmark()
            controller?.apply {
                setPlaybackParameters(PlaybackParameters(1.0f))
                _playbackSpeed.value = 1.0f
                setMediaItems(tracks.map(::toMediaItem), index, startPosMs)
                prepare()
                play()
                syncQueue()
                syncSnapshot()
            }
        }
    }

    /**
     * Syncs Media3's queue items to [tracks] at [activeIndex] (used by Undo & Deduplicate).
     * If the currently playing track is unchanged, updates only the items before/after it so
     * audio continues seamlessly without a glitch or restart.
     */
    fun syncQueuePreservingPlayback(tracks: List<Track>, activeIndex: Int) {
        if (tracks.isEmpty() || activeIndex !in tracks.indices) return
        enqueueOrRun {
            val active = controller ?: return@enqueueOrRun
            val targetId = tracks[activeIndex].id.toString()
            val curIdx = active.currentMediaItemIndex
            val curId = active.currentMediaItem?.mediaId
            if (curIdx in 0 until active.mediaItemCount && curId == targetId) {
                if (active.mediaItemCount > curIdx + 1) {
                    active.removeMediaItems(curIdx + 1, active.mediaItemCount)
                }
                if (curIdx > 0) {
                    active.removeMediaItems(0, curIdx)
                }
                val beforeItems = tracks.take(activeIndex).map(::toMediaItem)
                val afterItems = tracks.drop(activeIndex + 1).map(::toMediaItem)
                if (beforeItems.isNotEmpty()) active.addMediaItems(0, beforeItems)
                if (afterItems.isNotEmpty()) active.addMediaItems(afterItems)
                syncQueue()
                syncSnapshot()
            } else {
                val startPosMs = LongTrackBookmarkStore.getBookmarkMs(
                    context = appContext,
                    trackKey = targetId,
                    durationMs = tracks[activeIndex].durationMs
                )
                active.setMediaItems(tracks.map(::toMediaItem), activeIndex, startPosMs)
                active.prepare()
                active.play()
                syncQueue()
                syncSnapshot()
            }
        }
    }

    fun playPodcastEpisode(episode: PodcastEpisode, showTitle: String, startPositionMs: Long = 0L) {
        val audioUrl = episode.audioUrl?.trim()?.takeIf { it.isNotBlank() } ?: return
        val safeArtworkUri = episode.artworkUrl?.trim()?.takeIf { it.isNotBlank() }?.let { raw ->
            runCatching { Uri.parse(raw) }.getOrNull()
        }
        val item = MediaItem.Builder()
            .setMediaId("podcast:${episode.id}")
            .setUri(audioUrl)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(episode.title)
                    .setArtist(showTitle)
                    .setArtworkUri(safeArtworkUri)
                    .build()
            )
            .build()
        enqueueOrRun {
            controller?.apply {
                setMediaItem(item, startPositionMs.coerceAtLeast(0L))
                prepare()
                play()
                syncQueue()
                syncSnapshot()
            }
        }
    }

    fun setPlaybackSpeed(speed: Float) {
        setPlaybackSpeedAndPitch(speed, 1.0f)
    }

    fun setPlaybackSpeedAndPitch(speed: Float, pitch: Float) {
        val clampedSpeed = speed.coerceIn(0.5f, 2.5f)
        val clampedPitch = pitch.coerceIn(0.6f, 1.5f)
        _playbackSpeed.value = clampedSpeed
        _playbackPitch.value = clampedPitch
        enqueueOrRun {
            controller?.setPlaybackParameters(PlaybackParameters(clampedSpeed, clampedPitch))
        }
    }

    fun toggleAbLoopPoint() {
        val currentPos = _positionMs.value
        val (a, b) = _abLoop.value
        _abLoop.value = when {
            a == null -> currentPos to null
            b == null -> {
                if (currentPos > a + 1_000L) a to currentPos else null to null
            }
            else -> null to null
        }
    }

    fun clearAbLoop() {
        _abLoop.value = null to null
    }

    fun seekBy(deltaMs: Long) {
        enqueueOrRun {
            controller?.let { active ->
                val dur = active.duration.takeIf { it > 0L } ?: 0L
                val target = clampSeekTarget(active.currentPosition + deltaMs, dur)
                active.seekTo(target)
                _positionMs.value = target
            }
        }
    }

    fun playNext(track: Track) {
        enqueueOrRun {
            controller?.apply {
                val insertIndex = (currentMediaItemIndex + 1).coerceIn(0, mediaItemCount)
                addMediaItem(insertIndex, toMediaItem(track))
                syncQueue()
            }
        }
    }

    fun addToQueue(track: Track) {
        enqueueOrRun {
            controller?.apply {
                addMediaItem(toMediaItem(track))
                syncQueue()
            }
        }
    }

    fun addAllToQueue(tracks: List<Track>) {
        if (tracks.isEmpty()) return
        enqueueOrRun {
            controller?.apply {
                addMediaItems(tracks.map(::toMediaItem))
                syncQueue()
            }
        }
    }

    fun skipToQueueIndex(index: Int) {
        enqueueOrRun {
            controller?.apply {
                if (index in 0 until mediaItemCount) {
                    seekTo(index, 0L)
                    play()
                }
            }
        }
    }

    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        enqueueOrRun {
            controller?.apply {
                if (fromIndex in 0 until mediaItemCount && toIndex in 0 until mediaItemCount) {
                    moveMediaItem(fromIndex, toIndex)
                    syncQueue()
                }
            }
        }
    }

    fun removeQueueItem(index: Int) {
        enqueueOrRun {
            controller?.apply {
                if (index in 0 until mediaItemCount && mediaItemCount > 1) {
                    removeMediaItem(index)
                    syncQueue()
                }
            }
        }
    }

    fun pause() = enqueueOrRun { controller?.pause() }
    fun resume() = enqueueOrRun { controller?.play() }
    fun next() = enqueueOrRun {
        val active = controller ?: return@enqueueOrRun
        if (active.hasNextMediaItem()) {
            active.seekToNextMediaItem()
        } else if (active.mediaItemCount > 0 && active.repeatMode == Player.REPEAT_MODE_ALL) {
            active.seekTo(0, 0L)
        }
    }

    /**
     * Human-standard Previous behavior (matching Apple Music / Spotify / YouTube Music):
     * - If playback is past 3 seconds, restart the current track at 0:00.
     * - If within the first 3 seconds (or user double-taps Previous), jump to the previous track.
     */
    fun previous() = enqueueOrRun {
        val active = controller ?: return@enqueueOrRun
        val pos = active.currentPosition
        if (shouldRestartOnPrevious(pos, active.hasPreviousMediaItem())) {
            active.seekTo(0L)
            _positionMs.value = 0L
        } else if (active.hasPreviousMediaItem()) {
            active.seekToPreviousMediaItem()
        } else {
            active.seekTo(0L)
            _positionMs.value = 0L
        }
    }

    fun seekTo(positionMs: Long) {
        val dur = _durationMs.value.takeIf { it > 0L } ?: 0L
        val clamped = clampSeekTarget(positionMs, dur)
        _positionMs.value = clamped
        enqueueOrRun { controller?.seekTo(clamped) }
    }

    fun toggleShuffle() = enqueueOrRun {
        controller?.let { active ->
            active.shuffleModeEnabled = !active.shuffleModeEnabled
            _shuffleEnabled.value = active.shuffleModeEnabled
        }
    }

    fun cycleRepeatMode() = enqueueOrRun {
        controller?.let { active ->
            val nextMode = when (active.repeatMode) {
                Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                else -> Player.REPEAT_MODE_OFF
            }
            active.repeatMode = nextMode
            _repeatMode.value = nextMode
        }
    }

    fun setSleepTimer(minutes: Int) {
        sleepTimerJob?.cancel()
        if (minutes <= 0) {
            _sleepTimerRemainingMs.value = null
            SleepTimerLiveUpdate.cancel(appContext)
            enqueueOrRun { controller?.volume = 1.0f }
            return
        }
        val totalDurationMs = minutes * 60_000L
        val endTime = System.currentTimeMillis() + totalDurationMs
        val fadeWindowMs = 15_000L
        var lastLiveUpdateMs = 0L
        var enteredFadeNotified = false
        sleepTimerJob = scope.launch {
            while (isActive && !released) {
                val now = System.currentTimeMillis()
                val remaining = endTime - now
                if (remaining <= 0L) {
                    _sleepTimerRemainingMs.value = null
                    SleepTimerLiveUpdate.cancel(appContext)
                    enqueueOrRun {
                        controller?.pause()
                        controller?.volume = 1.0f
                        onSleepTimerExpired?.invoke()
                    }
                    break
                }
                val inFade = remaining <= fadeWindowMs
                if (inFade) {
                    val frac = (remaining.toFloat() / fadeWindowMs.toFloat()).coerceIn(0.05f, 1.0f)
                    enqueueOrRun { controller?.volume = frac }
                }
                if (lastLiveUpdateMs == 0L || (now - lastLiveUpdateMs >= 5_000L) || (inFade && !enteredFadeNotified)) {
                    lastLiveUpdateMs = now
                    if (inFade) enteredFadeNotified = true
                    SleepTimerLiveUpdate.postOrUpdate(
                        context = appContext,
                        totalDurationMs = totalDurationMs,
                        remainingMs = remaining,
                        endTimeMillis = endTime,
                        trackTitle = controller?.currentMediaItem?.mediaMetadata?.title?.toString()
                    )
                }
                _sleepTimerRemainingMs.value = remaining
                delay(500L)
            }
        }
    }

    fun setEqEnabled(enabled: Boolean) {
        _audioEffects.value = _audioEffects.value.copy(enabled = enabled)
        sendCommand(MusicPlaybackService.CMD_SET_EQ_ENABLED, Bundle().apply {
            putBoolean(MusicPlaybackService.ARG_ENABLED, enabled)
        })
    }

    fun applyEqPreset(presetIndex: Int) {
        val curves = mapOf(
            0 to listOf(0, 0, 0, 0, 0),
            1 to listOf(650, 450, 100, 0, 100),
            2 to listOf(-150, 250, 450, 200, -100),
            3 to listOf(500, 300, -100, 350, 550),
            4 to listOf(350, 200, -150, 250, 400),
            5 to listOf(450, 300, -50, 300, 500),
            6 to listOf(-200, 100, 500, 400, 100)
        )
        val curve = curves[presetIndex]
        val updatedBands = if (curve != null) {
            _audioEffects.value.bands.mapIndexed { idx, b -> b.copy(levelMb = curve.getOrElse(idx) { 0 }) }
        } else _audioEffects.value.bands
        _audioEffects.value = _audioEffects.value.copy(presetIndex = presetIndex, bands = updatedBands)
        sendCommand(MusicPlaybackService.CMD_SET_EQ_PRESET, Bundle().apply {
            putInt(MusicPlaybackService.ARG_PRESET_INDEX, presetIndex)
        })
    }

    fun setEqBandLevel(bandIndex: Int, levelMb: Int) {
        val updatedBands = _audioEffects.value.bands.map {
            if (it.index == bandIndex) it.copy(levelMb = levelMb) else it
        }
        _audioEffects.value = _audioEffects.value.copy(
            bands = updatedBands,
            presetIndex = _audioEffects.value.presetNames.lastIndex
        )
        sendCommand(MusicPlaybackService.CMD_SET_EQ_BAND, Bundle().apply {
            putInt(MusicPlaybackService.ARG_BAND_INDEX, bandIndex)
            putInt(MusicPlaybackService.ARG_LEVEL_MB, levelMb)
        })
    }

    fun setBassBoost(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _audioEffects.value = _audioEffects.value.copy(bassBoostStrength = clamped)
        sendCommand(MusicPlaybackService.CMD_SET_BASS_BOOST, Bundle().apply {
            putInt(MusicPlaybackService.ARG_STRENGTH, clamped)
        })
    }

    fun setVirtualizer(strength: Int) {
        val clamped = strength.coerceIn(0, 1000)
        _audioEffects.value = _audioEffects.value.copy(virtualizerStrength = clamped)
        sendCommand(MusicPlaybackService.CMD_SET_VIRTUALIZER, Bundle().apply {
            putInt(MusicPlaybackService.ARG_STRENGTH, clamped)
        })
    }

    fun setSkipSilenceEnabled(enabled: Boolean) {
        sendCommand(MusicPlaybackService.CMD_SET_SKIP_SILENCE, Bundle().apply {
            putBoolean(MusicPlaybackService.ARG_ENABLED, enabled)
        })
    }

    fun setMusicHapticsEnabled(enabled: Boolean) {
        sendCommand(MusicPlaybackService.CMD_SET_MUSIC_HAPTICS, Bundle().apply {
            putBoolean(MusicPlaybackService.ARG_ENABLED, enabled)
        })
    }

    fun cycleShuffleMode(onSmartShuffleEnabled: (() -> Unit)? = null) {
        val next = when (_shuffleMode.value) {
            ShuffleMode.OFF -> ShuffleMode.SHUFFLE
            ShuffleMode.SHUFFLE -> ShuffleMode.SMART_SHUFFLE
            ShuffleMode.SMART_SHUFFLE -> ShuffleMode.OFF
        }
        _shuffleMode.value = next
        val isShuffled = next != ShuffleMode.OFF
        _shuffleEnabled.value = isShuffled
        enqueueOrRun {
            controller?.shuffleModeEnabled = isShuffled
        }
        if (next == ShuffleMode.SMART_SHUFFLE) {
            onSmartShuffleEnabled?.invoke()
        }
    }

    fun clearUpcomingQueue() {
        enqueueOrRun {
            val c = controller ?: return@enqueueOrRun
            val currentIdx = c.currentMediaItemIndex
            val count = c.mediaItemCount
            if (currentIdx >= 0 && count > currentIdx + 1) {
                c.removeMediaItems(currentIdx + 1, count)
                syncSnapshot()
            }
        }
    }

    fun setSleepAfterSongs(songs: Int) {
        cancelSleepTimer()
        _sleepSongsRemaining.value = songs.coerceAtLeast(1)
    }

    fun setCrossfadeSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(0, 12)
        _audioEffects.value = _audioEffects.value.copy(crossfadeSeconds = clamped)
        sendCommand(MusicPlaybackService.CMD_SET_CROSSFADE, Bundle().apply {
            putInt(MusicPlaybackService.ARG_SECONDS, clamped)
        })
    }

    private fun sendCommand(action: String, args: Bundle) {
        enqueueOrRun {
            controller?.sendCustomCommand(SessionCommand(action, Bundle.EMPTY), args)
        }
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        _sleepTimerRemainingMs.value = null
        _sleepSongsRemaining.value = null
        SleepTimerLiveUpdate.cancel(appContext)
        enqueueOrRun { controller?.volume = 1.0f }
    }

    fun release() {
        if (released) return
        flushListeningTime()
        released = true
        stopPositionTicker()
        cancelSleepTimer()
        scope.cancel()
        synchronized(pendingCommands) { pendingCommands.clear() }
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        _connected.value = false
        executor.shutdownNow()
    }
}

internal const val PREVIOUS_RESTART_THRESHOLD_MS = 3_000L

/**
 * Standard human media-player rule: tapping Previous restarts the current song
 * when more than 3 seconds have played, and jumps to the previous track otherwise.
 */
internal fun shouldRestartOnPrevious(
    positionMs: Long,
    hasPreviousTrack: Boolean,
    thresholdMs: Long = PREVIOUS_RESTART_THRESHOLD_MS
): Boolean = positionMs > thresholdMs || !hasPreviousTrack

/**
 * Clamps any seek target cleanly into `[0, durationMs]` when track duration is known.
 */
internal fun clampSeekTarget(targetMs: Long, durationMs: Long): Long {
    val nonNegative = targetMs.coerceAtLeast(0L)
    return if (durationMs > 0L) nonNegative.coerceAtMost(durationMs) else nonNegative
}
