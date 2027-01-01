package com.prathyushin.musicgallery.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import com.prathyushin.musicgallery.ui.lockscreen.LockScreenPlayerActivity
import android.content.Context
import android.content.Intent
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaConstants
import com.prathyushin.musicgallery.widget.WidgetPlaybackSnapshot
import android.os.Bundle
import android.os.Handler
import android.net.wifi.WifiManager
import android.os.Looper
import android.os.PowerManager
import android.util.Size
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Metadata
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import android.util.Log
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.extractor.metadata.icy.IcyInfo
import java.nio.ByteBuffer
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import com.google.common.util.concurrent.SettableFuture
import java.util.concurrent.ConcurrentHashMap
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.R
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.SelfHostedMusicClient
import com.prathyushin.musicgallery.data.ServerProtocol
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import com.prathyushin.musicgallery.data.NetworkAudioStore
import com.prathyushin.musicgallery.data.plugins.PluginStore
import com.prathyushin.musicgallery.data.ActivePlaybackSignal
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.radio.SmartQueueDatabase
import com.prathyushin.musicgallery.widget.WidgetUpdater
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

@OptIn(UnstableApi::class)
class MusicPlaybackService : MediaLibraryService() {
    private var mediaSession: MediaLibrarySession? = null
    private var exoPlayer: ExoPlayer? = null
    private val preloadControl = QueueTargetPreloadControl()
    private var preloadCoordinator: QueuePreloadCoordinator? = null
    private var cachedStreamFactoryRef: androidx.media3.datasource.cache.CacheDataSource.Factory? = null
    private var streamUriResolverRef: MgStreamUriResolver? = null
    private var resolvingFactoryRef: androidx.media3.datasource.DataSource.Factory? = null
    private var activeTrackUri: String? = null
    private var activeTrackCacheKey: String? = null
    private val linUcbBandit = com.prathyushin.musicgallery.radio.OnDeviceLinUcbBandit()
    private val telemetrySessionId = "sess_${System.currentTimeMillis()}"
    private var activeTrackId: String? = null
    private var activeTrackArtist: String = ""
    private var activeTrackStartedMs: Long = 0L
    private var activeTrackDurationMs: Long = 0L
    private var activeTrackSeekBacks: Int = 0
    private var activeTrackReplays: Int = 0
    private var prevTrackId: String? = null
    private var prevTrackCompleted: Boolean = true
    private var unattendedConsecutiveTracks: Int = 0
    private var bitmapExecutor: ListeningExecutorService? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val autoSearchCache = ConcurrentHashMap<String, List<MediaItem>>()
    private lateinit var database: MusicGalleryDatabase
    private lateinit var smartQueueDb: SmartQueueDatabase
    private lateinit var sessionStore: SessionStore
    private var audioManager: AudioManager? = null
    private var audioDeviceCallback: AudioDeviceCallback? = null
    private var targetTrackVolume: Float = 1.0f
    private val effectsEngine = AudioEffectsEngine()
    private val hapticsEngine = MusicHapticsEngine()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var crossfadeRunnable: Runnable? = null
    private var fadeInRunnable: Runnable? = null
    private var loudnessCodecController: Any? = null
    private var lockScreenReceiver: BroadcastReceiver? = null
    private var ytFgsActive: Boolean = false
    private var streamingWakeLock: PowerManager.WakeLock? = null
    private var streamingWifiLock: WifiManager.WifiLock? = null

    @Volatile
    private var latestTeePeakAmplitude: Float = 0f

    @Volatile
    private var latestIcyTitle: String? = null

    override fun onCreate() {
        super.onCreate()
        database = MusicGalleryDatabase(applicationContext)
        smartQueueDb = SmartQueueDatabase.getInstance(applicationContext)
        sessionStore = SessionStore(applicationContext)
        val executor = MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(2))
        bitmapExecutor = executor

        val teeBufferSink = object : TeeAudioProcessor.AudioBufferSink {
            override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) = Unit
            override fun handleBuffer(buffer: ByteBuffer) {
                runCatching {
                    // Zero-allocation peak telemetry tap for visualizers/DSP
                    if (!buffer.hasRemaining()) return
                    val dup = buffer.duplicate()
                    var maxSample = 0
                    val step = 16
                    var i = dup.position()
                    val limit = dup.limit() - 1
                    while (i < limit) {
                        val lo = dup.get(i).toInt() and 0xFF
                        val hi = dup.get(i + 1).toInt()
                        val sample = kotlin.math.abs((hi shl 8) or lo)
                        if (sample > maxSample) maxSample = sample
                        i += step
                    }
                    val amp = (maxSample / 32768f).coerceIn(0f, 1f)
                    latestTeePeakAmplitude = amp
                    PlaybackTelemetryBus.updatePeakAmplitude(amp)
                }
            }
        }

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                // Preserve full 24-bit/32-bit dynamic range and high sample rates (96kHz/192kHz)
                // for Hi-Res FLAC/WAV masters and USB-C DACs instead of truncating to 16-bit PCM.
                val useFloatOutput = enableFloatOutput || Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(useFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(TeeAudioProcessor(teeBufferSink)))
                    .build()
            }
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(AppVersion.USER_AGENT)
            .setConnectTimeoutMs(6_000)
            .setReadTimeoutMs(10_000)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(mapOf("Icy-MetaData" to "1"))

        val upstreamFactory = DefaultDataSource.Factory(applicationContext, httpFactory)
        val streamResolver = MgStreamUriResolver(applicationContext)
        streamUriResolverRef = streamResolver
        val resolvingFactory = ResolvingDataSource.Factory(
            upstreamFactory,
            streamResolver
        )
        resolvingFactoryRef = resolvingFactory
        DualAudioCacheManager.warmUpAsync(applicationContext)
        serviceScope.launch(Dispatchers.IO) {
            runCatching { PluginStore(applicationContext).syncEnabledPluginsToRegistry() }
        }
        val cachedStreamFactory = DualAudioCacheManager.buildPlaybackCacheDataSourceFactory(
            applicationContext,
            resolvingFactory
        )
        cachedStreamFactoryRef = cachedStreamFactory as? androidx.media3.datasource.cache.CacheDataSource.Factory
        preloadCoordinator = QueuePreloadCoordinator(applicationContext, serviceScope, preloadControl)
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                val snaps = smartQueueDb.loadBanditSnapshots()
                if (snaps.isNotEmpty()) linUcbBandit.restoreSnapshots(snaps)
            }
        }
        val routingDataSourceFactory = LocalAndStreamDataSourceFactory(
            context = applicationContext,
            remoteFactory = cachedStreamFactory,
            liveDirectFactory = resolvingFactory
        )

        // Fast-start buffer profile: start internet audio in ~750ms instead of ExoPlayer's 2.5s default
        val fastLoadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                /* minBufferMs = */ 12_000,
                /* maxBufferMs = */ 45_000,
                /* bufferForPlaybackMs = */ 450,
                /* bufferForPlaybackAfterRebufferMs = */ 1_000
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val player = ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(fastLoadControl)
            .setMediaSourceFactory(DefaultMediaSourceFactory(routingDataSourceFactory))
            .build().apply {
            setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            setHandleAudioBecomingNoisy(true)
            setWakeMode(C.WAKE_MODE_LOCAL)
            skipSilenceEnabled = sessionStore.isSkipSilenceEnabled()
            pauseAtEndOfMediaItems = false
            playWhenReady = false
        }
        exoPlayer = player

        player.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                effectsEngine.attachToAudioSession(audioSessionId)
                hapticsEngine.attachToAudioSession(audioSessionId, sessionStore.isMusicHapticsEnabled())
                if (Build.VERSION.SDK_INT >= 35 && audioSessionId != C.AUDIO_SESSION_ID_UNSET) {
                    runCatching {
                        Api35LoudnessBridge.close(loudnessCodecController)
                        loudnessCodecController = Api35LoudnessBridge.create(audioSessionId)
                    }
                }
            }

            override fun onMetadata(metadata: Metadata) {
                for (i in 0 until metadata.length()) {
                    val entry = metadata[i]
                    if (entry is IcyInfo) {
                        val title = entry.title?.trim().orEmpty()
                        if (title.isNotEmpty() && title != latestIcyTitle) {
                            latestIcyTitle = title
                            PlaybackTelemetryBus.updateIcyTitle(title)
                        }
                    }
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK &&
                    oldPosition.mediaItemIndex == newPosition.mediaItemIndex
                ) {
                    unattendedConsecutiveTracks = 0
                    val rewindDelta = oldPosition.positionMs - newPosition.positionMs
                    if (rewindDelta >= 5_000L) {
                        activeTrackSeekBacks += 1
                    }
                    if (activeTrackDurationMs > 30_000L &&
                        oldPosition.positionMs >= (activeTrackDurationMs * 0.60).toLong() &&
                        newPosition.positionMs <= 5_000L
                    ) {
                        activeTrackReplays += 1
                    }
                }
            }

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val nowMs = System.currentTimeMillis()
                // Flush continuous skip-latency reward & LinUCB update for the outgoing track
                val outgoingId = activeTrackId
                if (outgoingId != null && activeTrackStartedMs > 0L) {
                    val listenMs = (nowMs - activeTrackStartedMs).coerceAtLeast(0L)
                    val durMs = activeTrackDurationMs.coerceAtLeast(1L)
                    val naturalAuto = reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                    val skipLatency = if (naturalAuto) null else listenMs
                    if (naturalAuto) unattendedConsecutiveTracks += 1 else unattendedConsecutiveTracks = 0
                    val seekBacks = activeTrackSeekBacks
                    val replays = activeTrackReplays
                    val outgoingArtist = activeTrackArtist
                    val prevDone = prevTrackCompleted
                    val previousId = prevTrackId
                    val unattended = unattendedConsecutiveTracks

                    serviceScope.launch(Dispatchers.IO) {
                        runCatching {
                            val rewardRes = com.prathyushin.musicgallery.radio.RewardShapingEngine.compute(
                                com.prathyushin.musicgallery.radio.PlaybackRewardInput(
                                    listenDurationMs = listenMs,
                                    trackDurationMs = durMs,
                                    seekBackCount = seekBacks,
                                    immediateReplayCount = replays,
                                    unattendedConsecutiveTracks = unattended
                                )
                            )
                            val cal = java.util.Calendar.getInstance()
                            val ctxVec = com.prathyushin.musicgallery.radio.BanditContextInput(
                                hourOfDay = cal.get(java.util.Calendar.HOUR_OF_DAY),
                                dayOfWeek = (cal.get(java.util.Calendar.DAY_OF_WEEK) - java.util.Calendar.SUNDAY).coerceIn(0, 6),
                                noveltyPref = sessionStore.getRadioTunerMode().tau
                            ).toUnitVector()
                            val sqDb = smartQueueDb
                            sqDb.recordTelemetryEvent(
                                sessionId = telemetrySessionId,
                                trackId = outgoingId,
                                sourceType = 0,
                                startedAtMs = activeTrackStartedMs,
                                listenDurationMs = listenMs,
                                trackDurationMs = durMs,
                                skipLatencyMs = skipLatency,
                                seekBackCount = seekBacks,
                                immediateReplay = replays,
                                queuedNext = false,
                                explicitLike = 0,
                                prevTrackCompleted = prevDone,
                                armId = 0,
                                contextVec = ctxVec,
                                computedReward = rewardRes.totalReward,
                                excludedFromTaste = !rewardRes.shouldUpdateModel
                            )
                            sqDb.updateTrackFreshness(
                                trackId = outgoingId,
                                artistKey = outgoingArtist,
                                playedAtMs = nowMs,
                                computedReward = rewardRes.totalReward,
                                excludedFromTaste = !rewardRes.shouldUpdateModel
                            )
                            if (previousId != null && rewardRes.totalReward > 0f) {
                                sqDb.recordCooccurrenceTransition(previousId, outgoingId, rewardRes.totalReward, nowMs)
                            }
                            if (rewardRes.shouldUpdateModel) {
                                linUcbBandit.update(0, ctxVec, rewardRes.totalReward)
                                sqDb.saveBanditSnapshots(linUcbBandit.exportSnapshots(nowMs))
                            }
                        }
                    }
                    prevTrackCompleted = naturalAuto || (durMs > 0L && listenMs >= (durMs * 0.75).toLong())
                    if (prevTrackCompleted) {
                        val finishedUri = activeTrackUri
                        val finishedKey = activeTrackCacheKey
                        val upstream = resolvingFactoryRef
                        if (upstream != null && !finishedUri.isNullOrBlank()) {
                            DualAudioCacheManager.cacheCompletedOrLikedTrackAsync(
                                context = applicationContext,
                                uri = finishedUri,
                                cacheKey = finishedKey,
                                upstreamFactory = upstream
                            )
                        }
                    }
                    prevTrackId = outgoingId
                }

                // Start tracking incoming track
                activeTrackId = mediaItem?.mediaId?.takeIf { it.isNotBlank() }
                activeTrackUri = mediaItem?.localConfiguration?.uri?.toString()
                activeTrackCacheKey = mediaItem?.localConfiguration?.customCacheKey
                    ?.takeIf { it.isNotBlank() }
                    ?: mediaItem?.mediaId?.takeIf { it.isNotBlank() }
                activeTrackArtist = mediaItem?.mediaMetadata?.artist?.toString().orEmpty()
                activeTrackStartedMs = nowMs
                activeTrackDurationMs = player.duration.takeIf { it > 0L } ?: 0L
                activeTrackSeekBacks = 0
                activeTrackReplays = 0

                // Sync Media3 sliding-window preloading, virtual stream ID prefetch (next 2-3 items),
                // and Wi-Fi-gated byte-range pre-caching
                val queueList = (0 until player.mediaItemCount).map { player.getMediaItemAt(it) }
                preloadCoordinator?.syncWindow(
                    preloadManager = null,
                    queueItems = queueList,
                    currentIndex = player.currentMediaItemIndex,
                    cacheDataSourceFactory = cachedStreamFactoryRef,
                    wifiOnlyPreCache = sessionStore.isWifiOnlyHybridEnabled(),
                    streamUriResolver = streamUriResolverRef
                )

                latestIcyTitle = null
                PlaybackTelemetryBus.updateIcyTitle(null)
                publishLiveAudioStats(player)
                runCatching { refreshCustomLayout() }
                targetTrackVolume = computeNormalizedVolume(mediaItem)
                dispatchSelfHostedTelemetry(mediaItem)
                fadeInIfNeeded(player)
                updateHomeWidgets()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying && ytFgsActive) { stopYtForegroundSession(removeNotification = false) }
                ActivePlaybackSignal.update(isPlaying, System.currentTimeMillis())
                if (isPlaying) {
                    if (effectsEngine.state.crossfadeSeconds <= 0) {
                        player.volume = targetTrackVolume.coerceIn(0.45f, 1.0f)
                    }
                    scheduleCrossfadeMonitor()
                } else {
                    stopCrossfadeMonitor()
                }
                updateHomeWidgets()
            }

            override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
                runCatching { refreshCustomLayout() }
            }

            override fun onRepeatModeChanged(repeatMode: Int) {
                runCatching { refreshCustomLayout() }
            }

            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                publishLiveAudioStats(player)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY) {
                    publishLiveAudioStats(player)
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("MusicPlaybackService", "Playback error (${error.errorCodeName}): ${error.message}", error)
                val failedItem = player.currentMediaItem
                val failedUri = failedItem?.localConfiguration?.uri
                if (failedUri != null && MgStreamUriResolver.isVirtualStreamScheme(failedUri.scheme)) {
                    MgStreamUriResolver.parseStreamUri(failedUri)?.let { parsed ->
                        MgStreamUriResolver.invalidate(parsed.provider, parsed.itemId, parsed.qualityTier)
                        com.prathyushin.musicgallery.data.sources.SourceHealthRegistry.markUnhealthy(parsed.provider)
                    }
                }
                // Offline fallback: if network is unavailable, skip uncached remote items to the next local/cached track
                val nextLocalOrCachedIdx = findNextPlayableOfflineIndex(player)
                if (nextLocalOrCachedIdx != null && nextLocalOrCachedIdx != player.currentMediaItemIndex) {
                    runCatching {
                        player.seekToDefaultPosition(nextLocalOrCachedIdx)
                        player.prepare()
                        player.play()
                    }
                }
            }
        })

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        val sessionActivity = PendingIntent.getActivity(
            this,
            1001,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        ensurePublicPlaybackChannel()
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .setChannelId(CHANNEL_ID)
            .setChannelName(R.string.playback_channel_name)
            .build().apply {
                setSmallIcon(R.drawable.ic_music_notification)
            }
        setMediaNotificationProvider(notificationProvider)

        val callback = object : MediaLibrarySession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS.buildUpon()
                    .add(SessionCommand(CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_TOGGLE_SHUFFLE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
                    .add(SessionCommand(CMD_START_DRIVE_RADIO, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_EQ_ENABLED, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_EQ_BAND, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_EQ_PRESET, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_BASS_BOOST, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_VIRTUALIZER, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_CROSSFADE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_SKIP_SILENCE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_MUSIC_HAPTICS, Bundle.EMPTY))
                    .add(SessionCommand(CMD_PODCAST_REWIND_15, Bundle.EMPTY))
                    .add(SessionCommand(CMD_PODCAST_FORWARD_30, Bundle.EMPTY))
                    .add(SessionCommand(CMD_PODCAST_CYCLE_SPEED, Bundle.EMPTY))
                    .build()

                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setMediaButtonPreferences(runCatching { buildMediaButtonPreferences(session.player) }.getOrElse { ImmutableList.of() })
                    .build()
            }

            override fun onCustomCommand(
                session: MediaSession,
                controller: MediaSession.ControllerInfo,
                customCommand: SessionCommand,
                args: Bundle
            ): ListenableFuture<SessionResult> {
                when (customCommand.customAction) {
                    CMD_TOGGLE_FAVORITE -> {
                        val current = session.player.currentMediaItem
                        val trackId = current?.mediaId?.toLongOrNull()
                        if (trackId != null) {
                            val nowLiked = database.toggleFavorite(trackId)
                            if (nowLiked) {
                                val upstream = resolvingFactoryRef
                                val uri = current.localConfiguration?.uri?.toString()
                                val key = current.localConfiguration?.customCacheKey
                                    ?.takeIf { it.isNotBlank() }
                                    ?: current.mediaId.takeIf { it.isNotBlank() }
                                if (upstream != null && !uri.isNullOrBlank()) {
                                    DualAudioCacheManager.cacheCompletedOrLikedTrackAsync(
                                        context = applicationContext,
                                        uri = uri,
                                        cacheKey = key,
                                        upstreamFactory = upstream
                                    )
                                }
                            }
                            refreshCustomLayout()
                        }
                    }
                    CMD_TOGGLE_SHUFFLE -> {
                        val p = session.player
                        p.shuffleModeEnabled = !p.shuffleModeEnabled
                        refreshCustomLayout()
                    }
                    CMD_START_DRIVE_RADIO -> {
                        val (tracks, favs, playlists) = AndroidAutoLibraryBrowser.loadSnapshot(applicationContext, database)
                        val actionItem = MediaItem.Builder()
                            .setMediaId(AndroidAutoLibraryBrowser.ACTION_DRIVE_RADIO)
                            .build()
                        val (queue, startIdx, shuffle) = AndroidAutoLibraryBrowser.buildContextQueue(
                            listOf(actionItem), tracks, favs, playlists
                        )
                        if (queue.isNotEmpty()) {
                            session.player.shuffleModeEnabled = shuffle
                            session.player.setMediaItems(queue, startIdx, 0L)
                            session.player.prepare()
                            session.player.play()
                            refreshCustomLayout()
                        }
                    }
                    CMD_CYCLE_REPEAT -> {
                        val p = session.player
                        p.repeatMode = when (p.repeatMode) {
                            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                            else -> Player.REPEAT_MODE_OFF
                        }
                        refreshCustomLayout()
                    }
                    CMD_SET_EQ_ENABLED -> {
                        effectsEngine.setEnabled(args.getBoolean(ARG_ENABLED, false))
                    }
                    CMD_SET_EQ_BAND -> {
                        effectsEngine.setBandLevel(
                            args.getInt(ARG_BAND_INDEX, 0),
                            args.getInt(ARG_LEVEL_MB, 0)
                        )
                    }
                    CMD_SET_EQ_PRESET -> {
                        effectsEngine.applyPreset(args.getInt(ARG_PRESET_INDEX, 0))
                    }
                    CMD_SET_BASS_BOOST -> {
                        effectsEngine.setBassBoost(args.getInt(ARG_STRENGTH, 0))
                    }
                    CMD_SET_VIRTUALIZER -> {
                        effectsEngine.setVirtualizer(args.getInt(ARG_STRENGTH, 0))
                    }
                    CMD_SET_CROSSFADE -> {
                        effectsEngine.setCrossfadeSeconds(args.getInt(ARG_SECONDS, 0))
                    }
                    CMD_SET_SKIP_SILENCE -> {
                        exoPlayer?.skipSilenceEnabled = args.getBoolean(ARG_ENABLED, false)
                    }
                    CMD_SET_MUSIC_HAPTICS -> {
                        val enabled = args.getBoolean(ARG_ENABLED, false)
                        val sid = exoPlayer?.audioSessionId ?: 0
                        if (sid != 0) hapticsEngine.attachToAudioSession(sid, enabled) else hapticsEngine.setEnabled(enabled)
                    }
                    CMD_PODCAST_REWIND_15 -> {
                        val p = exoPlayer
                        if (p != null) p.seekTo((p.currentPosition - 15_000L).coerceAtLeast(0L))
                    }
                    CMD_PODCAST_FORWARD_30 -> {
                        val p = exoPlayer
                        if (p != null) {
                            val dur = p.duration.takeIf { it > 0L } ?: Long.MAX_VALUE
                            p.seekTo((p.currentPosition + 30_000L).coerceAtMost(dur))
                        }
                    }
                    CMD_PODCAST_CYCLE_SPEED -> {
                        val p = exoPlayer
                        if (p != null) {
                            val speeds = listOf(1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
                            val cur = p.playbackParameters.speed
                            val next = speeds.firstOrNull { it > cur + 0.05f } ?: speeds.first()
                            p.setPlaybackSpeed(next)
                            refreshCustomLayout()
                        }
                    }
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val isRecent = params?.isRecent == true
                return Futures.immediateFuture(
                    LibraryResult.ofItem(AndroidAutoLibraryBrowser.rootItem(isRecent = isRecent), params)
                )
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                if (AndroidAutoLibraryBrowser.isAsyncStreamingNode(parentId)) {
                    val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
                    serviceScope.launch(Dispatchers.IO) {
                        runCatching {
                            val all = AndroidAutoLibraryBrowser.fetchStreamingChildren(applicationContext, parentId)
                            val safePage = page.coerceAtLeast(0)
                            val safeSize = pageSize.coerceIn(1, 50)
                            val from = (safePage * safeSize).coerceAtMost(all.size)
                            val to = (from + safeSize).coerceAtMost(all.size)
                            future.set(LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params))
                        }.onFailure {
                            future.set(LibraryResult.ofItemList(ImmutableList.of(), params))
                        }
                    }
                    return future
                }
                val (tracks, favs, playlists) = AndroidAutoLibraryBrowser.loadSnapshot(applicationContext, database)
                val recentIds = sessionStore.loadMusicSession()?.queueIds.orEmpty()
                val all = AndroidAutoLibraryBrowser.getChildren(parentId, tracks, favs, playlists, recentIds)
                val safePage = page.coerceAtLeast(0)
                val safeSize = pageSize.coerceIn(1, 50)
                val from = (safePage * safeSize).coerceAtMost(all.size)
                val to = (from + safeSize).coerceAtMost(all.size)
                return Futures.immediateFuture(
                    LibraryResult.ofItemList(ImmutableList.copyOf(all.subList(from, to)), params)
                )
            }

            override fun onGetItem(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                mediaId: String
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val (tracks, favs, playlists) = AndroidAutoLibraryBrowser.loadSnapshot(applicationContext, database)
                val item = AndroidAutoLibraryBrowser.getItem(mediaId, tracks, favs, playlists)
                    ?: return Futures.immediateFuture(LibraryResult.ofError(LibraryResult.RESULT_ERROR_BAD_VALUE))
                return Futures.immediateFuture(LibraryResult.ofItem(item, null))
            }

            override fun onSearch(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<Void>> {
                val future = SettableFuture.create<LibraryResult<Void>>()
                serviceScope.launch(Dispatchers.IO) {
                    val tracks = AndroidAutoLibraryBrowser.queryDeviceTracks(applicationContext)
                    val results = AndroidAutoLibraryBrowser.searchHybrid(applicationContext, query, tracks)
                    autoSearchCache[query.trim().lowercase()] = results
                    session.notifySearchResultChanged(browser, query, results.size, params)
                    future.set(LibraryResult.ofVoid(params))
                }
                return future
            }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val cached = autoSearchCache[query.trim().lowercase()]
                if (cached != null) {
                    val safePage = page.coerceAtLeast(0)
                    val safeSize = pageSize.coerceIn(1, 50)
                    val from = (safePage * safeSize).coerceAtMost(cached.size)
                    val to = (from + safeSize).coerceAtMost(cached.size)
                    return Futures.immediateFuture(
                        LibraryResult.ofItemList(ImmutableList.copyOf(cached.subList(from, to)), params)
                    )
                }
                val future = SettableFuture.create<LibraryResult<ImmutableList<MediaItem>>>()
                serviceScope.launch(Dispatchers.IO) {
                    val tracks = AndroidAutoLibraryBrowser.queryDeviceTracks(applicationContext)
                    val results = AndroidAutoLibraryBrowser.searchHybrid(applicationContext, query, tracks)
                    autoSearchCache[query.trim().lowercase()] = results
                    val safePage = page.coerceAtLeast(0)
                    val safeSize = pageSize.coerceIn(1, 50)
                    val from = (safePage * safeSize).coerceAtMost(results.size)
                    val to = (from + safeSize).coerceAtMost(results.size)
                    future.set(LibraryResult.ofItemList(ImmutableList.copyOf(results.subList(from, to)), params))
                }
                return future
            }

            override fun onSetMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>,
                startIndex: Int,
                startPositionMs: Long
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val first = mediaItems.firstOrNull()
                val voiceQuery = first?.requestMetadata?.searchQuery?.trim().orEmpty()
                if (voiceQuery.isNotBlank()) {
                    // Hands-free Google Assistant voice playback ("Hey Google, play X on Music Gallery")
                    val future = SettableFuture.create<MediaSession.MediaItemsWithStartPosition>()
                    serviceScope.launch(Dispatchers.IO) {
                        val tracks = AndroidAutoLibraryBrowser.queryDeviceTracks(applicationContext)
                        val hits = AndroidAutoLibraryBrowser.searchHybrid(applicationContext, voiceQuery, tracks)
                        val finalQueue = hits.ifEmpty {
                            tracks.shuffled().take(40).map { with(AndroidAutoLibraryBrowser) { it.toPlayableMediaItem() } }
                        }
                        future.set(MediaSession.MediaItemsWithStartPosition(finalQueue, 0, 0L))
                    }
                    return future
                }

                val isAutoActionOrContext = mediaItems.size == 1 && first != null && (
                    first.mediaId.startsWith("mg_auto_action:") ||
                        first.mediaMetadata.extras?.containsKey(AndroidAutoLibraryBrowser.EXTRA_QUEUE_CONTEXT) == true ||
                        first.localConfiguration?.uri == null ||
                        first.localConfiguration?.uri == Uri.EMPTY
                    )

                if (isAutoActionOrContext) {
                    val (tracks, favs, playlists) = AndroidAutoLibraryBrowser.loadSnapshot(applicationContext, database)
                    val (queue, resolvedStartIdx, enableShuffle) = AndroidAutoLibraryBrowser.buildContextQueue(
                        mediaItems, tracks, favs, playlists
                    )
                    if (enableShuffle) {
                        mainHandler.post { mediaSession.player.shuffleModeEnabled = true }
                    }
                    return Futures.immediateFuture(
                        MediaSession.MediaItemsWithStartPosition(queue, resolvedStartIdx, 0L)
                    )
                }

                val tracks = AndroidAutoLibraryBrowser.queryDeviceTracks(applicationContext)
                val resolved = AndroidAutoLibraryBrowser.resolvePlayableItems(mediaItems, tracks)
                val safeIdx = if (startIndex in resolved.indices) startIndex else 0
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(resolved, safeIdx, startPositionMs.coerceAtLeast(0L))
                )
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<MutableList<MediaItem>> {
                val firstQuery = mediaItems.firstOrNull()?.requestMetadata?.searchQuery?.trim().orEmpty()
                if (firstQuery.isNotBlank()) {
                    val future = SettableFuture.create<MutableList<MediaItem>>()
                    serviceScope.launch(Dispatchers.IO) {
                        val tracks = AndroidAutoLibraryBrowser.queryDeviceTracks(applicationContext)
                        val hits = AndroidAutoLibraryBrowser.searchHybrid(applicationContext, firstQuery, tracks)
                        future.set(hits.toMutableList())
                    }
                    return future
                }
                val tracks = AndroidAutoLibraryBrowser.queryDeviceTracks(applicationContext)
                val resolved = AndroidAutoLibraryBrowser.resolvePlayableItems(mediaItems, tracks).toMutableList()
                return Futures.immediateFuture(resolved)
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val exec = bitmapExecutor
                    ?: return Futures.immediateFailedFuture(IllegalStateException("Executor unavailable"))
                return exec.submit<MediaSession.MediaItemsWithStartPosition> {
                    val restored = sessionStore.loadMusicSession()
                    val unifiedRestored = UnifiedQueueRepository.restorePersistedQueue(applicationContext)
                    val deviceTracks = AndroidAutoLibraryBrowser.queryDeviceTracks(applicationContext)
                    val trackById = deviceTracks.associateBy { it.id } +
                        unifiedRestored?.tracks.orEmpty().associateBy { it.id }

                    val savedTrackId = restored?.currentTrackId
                    val orderedTracks = when {
                        savedTrackId == null -> emptyList()
                        unifiedRestored != null && unifiedRestored.tracks.any { it.id == savedTrackId } -> {
                            unifiedRestored.tracks
                        }
                        restored.queueIds.isNotEmpty() -> {
                            restored.queueIds.mapNotNull { trackById[it] }
                                .takeIf { list -> list.any { it.id == savedTrackId } }
                                .orEmpty()
                        }
                        else -> emptyList()
                    }
                    if (orderedTracks.isEmpty() || savedTrackId == null) {
                        return@submit MediaSession.MediaItemsWithStartPosition(
                            emptyList(),
                            androidx.media3.common.C.INDEX_UNSET,
                            androidx.media3.common.C.TIME_UNSET
                        )
                    }

                    val startIndex = orderedTracks.indexOfFirst { it.id == savedTrackId }
                    if (startIndex < 0) {
                        return@submit MediaSession.MediaItemsWithStartPosition(
                            emptyList(),
                            androidx.media3.common.C.INDEX_UNSET,
                            androidx.media3.common.C.TIME_UNSET
                        )
                    }
                    val startPositionMs = restored.positionMs.coerceAtLeast(0L)

                    val mediaItems = orderedTracks.mapIndexed { idx, track ->
                        val isCurrent = idx == startIndex
                        val pct = if (isCurrent && track.durationMs > 0L) {
                            (startPositionMs.toDouble() / track.durationMs.toDouble()).coerceIn(0.0, 1.0)
                        } else 0.0
                        val extras = Bundle().apply {
                            putInt(
                                MediaConstants.EXTRAS_KEY_COMPLETION_STATUS,
                                if (isCurrent && startPositionMs > 0L) {
                                    MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_PARTIALLY_PLAYED
                                } else {
                                    MediaConstants.EXTRAS_VALUE_COMPLETION_STATUS_NOT_PLAYED
                                }
                            )
                            putDouble(MediaConstants.EXTRAS_KEY_COMPLETION_PERCENTAGE, pct)
                        }
                        val meta = MediaMetadata.Builder()
                            .setTitle(track.title)
                            .setArtist(track.artist)
                            .setAlbumTitle(track.album)
                            .setArtworkUri(track.artworkUri?.let(Uri::parse))
                            .setIsPlayable(true)
                            .setIsBrowsable(false)
                            .setExtras(extras)
                            .build()
                        MediaItem.Builder()
                            .setMediaId(track.id.toString())
                            .setUri(track.contentUri ?: "")
                            .setMediaMetadata(meta)
                            .build()
                    }
                    MediaSession.MediaItemsWithStartPosition(mediaItems, startIndex, startPositionMs)
                }
            }
        }

        val sessionPlayer = DualSpaceForwardingPlayer(player)
        val sessionExtras = Bundle().apply {
            putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_PREV, true)
            putBoolean(MediaConstants.EXTRAS_KEY_SLOT_RESERVATION_SEEK_TO_NEXT, true)
        }
        mediaSession = MediaLibrarySession.Builder(this, sessionPlayer, callback)
            .setSessionActivity(sessionActivity)
            .setExtras(sessionExtras)
            .setBitmapLoader(ScopedArtworkBitmapLoader(executor))
            .build()

        refreshCustomLayout()

        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioManager = am
        val deviceCb = object : AudioDeviceCallback() {
            private fun isBluetoothSink(dev: AudioDeviceInfo): Boolean = dev.isSink && (
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
                )

            private fun isWiredOrUsbSink(dev: AudioDeviceInfo): Boolean = dev.isSink && (
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    dev.type == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    dev.type == AudioDeviceInfo.TYPE_USB_ACCESSORY ||
                    dev.type == AudioDeviceInfo.TYPE_AUX_LINE
                )

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                if (removedDevices.any(::isBluetoothSink)) {
                    val wasPlaying = exoPlayer?.isPlaying == true || exoPlayer?.playWhenReady == true
                    sessionStore.setWasPlayingBeforeBtDisconnect(wasPlaying)
                }
            }

            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                val p = exoPlayer ?: return
                if (p.mediaItemCount == 0) return
                val hasBt = addedDevices.any(::isBluetoothSink)
                val hasWired = addedDevices.any(::isWiredOrUsbSink)
                val shouldResumeBt = hasBt && (
                    sessionStore.isHeadsetAutoResumeEnabled() ||
                        (sessionStore.isBluetoothAutoResumeEnabled() && sessionStore.wasPlayingBeforeBtDisconnect())
                    )
                val shouldResumeWired = hasWired && sessionStore.isHeadsetAutoResumeEnabled()
                if ((shouldResumeBt || shouldResumeWired) && !p.isPlaying) {
                    sessionStore.setWasPlayingBeforeBtDisconnect(false)
                    p.play()
                }
            }
        }
        audioDeviceCallback = deviceCb
        runCatching { am?.registerAudioDeviceCallback(deviceCb, mainHandler) }
        registerLockScreenReceiver()
        mainHandler.post { WidgetUpdater.publishGeneratedPreviews(applicationContext) }
    }

    private fun isPodcastMediaItem(item: MediaItem?): Boolean {
        val id = item?.mediaId.orEmpty()
        return id.startsWith("podcast:") || id.startsWith("episode:")
    }

    private fun buildMediaButtonPreferences(player: Player): ImmutableList<CommandButton> {
        val item = player.currentMediaItem
        if (isPodcastMediaItem(item)) {
            val speedLabel = String.format(java.util.Locale.US, "%.2gx", player.playbackParameters.speed)
            val rewind15 = CommandButton.Builder(CommandButton.ICON_SKIP_BACK_15)
                .setDisplayName("Rewind 15s")
                .setSlots(CommandButton.SLOT_BACK)
                .setSessionCommand(SessionCommand(CMD_PODCAST_REWIND_15, Bundle.EMPTY))
                .build()
            val forward30 = CommandButton.Builder(CommandButton.ICON_SKIP_FORWARD_30)
                .setDisplayName("Forward 30s")
                .setSlots(CommandButton.SLOT_FORWARD)
                .setSessionCommand(SessionCommand(CMD_PODCAST_FORWARD_30, Bundle.EMPTY))
                .build()
            val speedBtn = CommandButton.Builder(CommandButton.ICON_PLAYBACK_SPEED)
                .setDisplayName("Speed $speedLabel")
                .setSlots(CommandButton.SLOT_OVERFLOW)
                .setSessionCommand(SessionCommand(CMD_PODCAST_CYCLE_SPEED, Bundle.EMPTY))
                .build()
            return ImmutableList.of(rewind15, forward30, speedBtn)
        }

        val currentId = item?.mediaId?.toLongOrNull()
        val isFavorite = currentId != null && currentId in database.getFavoriteIds()
        val favButton = CommandButton.Builder(
            if (isFavorite) CommandButton.ICON_HEART_FILLED else CommandButton.ICON_HEART_UNFILLED
        )
            .setDisplayName(if (isFavorite) "Remove favorite" else "Add to favorites")
            .setCustomIconResId(if (isFavorite) R.drawable.ic_notif_fav_on else R.drawable.ic_notif_fav_off)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .setSessionCommand(SessionCommand(CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
            .build()

        val repeatIcon = when (player.repeatMode) {
            Player.REPEAT_MODE_ONE -> CommandButton.ICON_REPEAT_ONE
            Player.REPEAT_MODE_ALL -> CommandButton.ICON_REPEAT_ALL
            else -> CommandButton.ICON_REPEAT_OFF
        }
        val repeatButton = CommandButton.Builder(repeatIcon)
            .setDisplayName("Repeat")
            .setCustomIconResId(R.drawable.ic_notif_repeat)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .setSessionCommand(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
            .build()

        val shuffleOn = player.shuffleModeEnabled
        val shuffleButton = CommandButton.Builder(
            if (shuffleOn) CommandButton.ICON_SHUFFLE_ON else CommandButton.ICON_SHUFFLE_OFF
        )
            .setDisplayName(if (shuffleOn) "Shuffle On" else "Shuffle Off")
            .setCustomIconResId(if (shuffleOn) R.drawable.ic_notif_shuffle_on else R.drawable.ic_notif_shuffle_off)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .setSessionCommand(SessionCommand(CMD_TOGGLE_SHUFFLE, Bundle.EMPTY))
            .build()

        val radioButton = CommandButton.Builder(CommandButton.ICON_RADIO)
            .setDisplayName("Drive Radio")
            .setCustomIconResId(R.drawable.ic_notif_radio)
            .setSlots(CommandButton.SLOT_OVERFLOW)
            .setSessionCommand(SessionCommand(CMD_START_DRIVE_RADIO, Bundle.EMPTY))
            .build()

        return ImmutableList.of(favButton, shuffleButton, repeatButton, radioButton)
    }

    private fun refreshCustomLayout() {
        val session = mediaSession ?: return
        val buttons = buildMediaButtonPreferences(session.player)
        session.setMediaButtonPreferences(buttons)
    }

    private var lastSubsonicRemoteId: String? = null
    private var lastSubsonicTitle: String = ""
    private var lastSubsonicArtist: String = ""
    private var lastSubsonicAlbum: String = ""
    private var lastSubsonicDurationMs: Long = 0L
    private var lastSubsonicStartedAtMs: Long = 0L

    private fun dispatchSelfHostedTelemetry(mediaItem: MediaItem?) {
        val prevId = lastSubsonicRemoteId
        val prevTitle = lastSubsonicTitle
        val prevArtist = lastSubsonicArtist
        val prevAlbum = lastSubsonicAlbum
        val prevDur = lastSubsonicDurationMs
        val prevStart = lastSubsonicStartedAtMs
        val now = System.currentTimeMillis()
        if (!prevId.isNullOrBlank() && now - prevStart >= 30_000L) {
            serviceScope.launch(Dispatchers.IO) {
                runCatching {
                    val cfg = NetworkAudioStore(applicationContext).loadServerConfig()
                    if (cfg.isConfigured && cfg.protocol == ServerProtocol.SUBSONIC) {
                        database.enqueueScrobbleOutbox(
                            provider = "opensubsonic",
                            remoteItemId = prevId,
                            title = prevTitle,
                            artist = prevArtist,
                            album = prevAlbum,
                            durationMs = prevDur,
                            playedAtEpochSec = now / 1000L
                        )
                        SelfHostedMusicClient.syncOpenSubsonicOutbox(applicationContext, cfg)
                    }
                }
            }
        }
        val extras = mediaItem?.mediaMetadata?.extras
        val sourceType = extras?.getString("mg_source_type").orEmpty()
        val protocol = extras?.getString("mg_server_protocol").orEmpty()
        val remoteId = extras?.getString("mg_remote_item_id").orEmpty()
        if (sourceType == "SELF_HOSTED" && protocol.equals("OPENSUBSONIC", ignoreCase = true) && remoteId.isNotBlank()) {
            lastSubsonicRemoteId = remoteId
            lastSubsonicTitle = mediaItem?.mediaMetadata?.title?.toString().orEmpty()
            lastSubsonicArtist = mediaItem?.mediaMetadata?.artist?.toString().orEmpty()
            lastSubsonicAlbum = mediaItem?.mediaMetadata?.albumTitle?.toString().orEmpty()
            lastSubsonicDurationMs = exoPlayer?.duration?.takeIf { it > 0L } ?: 0L
            lastSubsonicStartedAtMs = now
            serviceScope.launch(Dispatchers.IO) {
                runCatching {
                    val cfg = NetworkAudioStore(applicationContext).loadServerConfig()
                    if (cfg.isConfigured) {
                        SelfHostedMusicClient.reportOpenSubsonicNowPlaying(cfg, remoteId)
                        SelfHostedMusicClient.syncOpenSubsonicOutbox(applicationContext, cfg)
                    }
                }
            }
        } else {
            lastSubsonicRemoteId = null
            lastSubsonicStartedAtMs = 0L
        }
    }

    private fun computeNormalizedVolume(mediaItem: MediaItem?): Float {
        if (mediaItem == null || !sessionStore.isVolumeNormalizationEnabled()) return 1.0f
        // Tier 1: Local acoustic RMS from Room smartQueueDb
        val trackId = mediaItem.mediaId.toLongOrNull()
        val localRms = if (trackId != null && trackId > 0L) {
            runCatching { smartQueueDb.getTrackByMediaStoreId(trackId)?.rmsDb }.getOrNull()
        } else null
        if (localRms != null) return VolumeNormalizer.computeGainForRmsDb(localRms)
        // Tier 2: Server-supplied loudness / ReplayGain dB metadata
        val extras = mediaItem.mediaMetadata.extras
        if (extras != null && extras.containsKey("mg_server_loudness_db")) {
            val serverDb = extras.getFloat("mg_server_loudness_db", Float.NaN)
            if (serverDb.isFinite()) {
                return VolumeNormalizer.computeGainForRmsDb(serverDb)
            }
        }
        // Tier 3: Hardware LoudnessCodecController (API 35+) / unity gain fallback
        return 1.0f
    }

    private fun equalPowerGain(progress: Float): Float {
        val clamped = progress.coerceIn(0f, 1f)
        return kotlin.math.sin(clamped * (Math.PI / 2.0)).toFloat()
    }

    private fun fadeInIfNeeded(player: ExoPlayer) {
        fadeInRunnable?.let { mainHandler.removeCallbacks(it) }
        fadeInRunnable = null
        val target = targetTrackVolume.coerceIn(0.45f, 1.0f)
        val cfMs = effectsEngine.state.crossfadeSeconds * 1000L
        if (cfMs <= 0L) {
            player.volume = target
            return
        }
        // Silky equal-power sine fade-in (smooth perceived loudness like fluid AutoMix transitions)
        player.volume = 0.08f * target
        val start = System.currentTimeMillis()
        val ramp = object : Runnable {
            override fun run() {
                val active = exoPlayer ?: return
                val elapsed = System.currentTimeMillis() - start
                val frac = (elapsed.toFloat() / cfMs.toFloat()).coerceIn(0f, 1f)
                val curve = equalPowerGain(frac)
                active.volume = (0.08f + 0.92f * curve) * target
                if (frac < 1f) {
                    mainHandler.postDelayed(this, 40L)
                } else {
                    fadeInRunnable = null
                }
            }
        }
        fadeInRunnable = ramp
        mainHandler.post(ramp)
    }

    private fun scheduleCrossfadeMonitor() {
        stopCrossfadeMonitor()
        val monitor = object : Runnable {
            override fun run() {
                val player = exoPlayer ?: return
                val cfMs = effectsEngine.state.crossfadeSeconds * 1000L
                val target = targetTrackVolume.coerceIn(0.45f, 1.0f)
                if (cfMs > 0L && player.isPlaying && player.duration > cfMs * 2) {
                    val remaining = player.duration - player.currentPosition
                    if (remaining in 1L..cfMs) {
                        val frac = (remaining.toFloat() / cfMs.toFloat()).coerceIn(0f, 1f)
                        val curve = equalPowerGain(frac)
                        player.volume = (0.08f + 0.92f * curve) * target
                        mainHandler.postDelayed(this, 40L)
                        return
                    }
                }
                if (player.isPlaying) {
                    mainHandler.postDelayed(this, 100L)
                }
            }
        }
        crossfadeRunnable = monitor
        mainHandler.post(monitor)
    }

    private fun stopCrossfadeMonitor() {
        crossfadeRunnable?.let { mainHandler.removeCallbacks(it) }
        crossfadeRunnable = null
        fadeInRunnable?.let { mainHandler.removeCallbacks(it) }
        fadeInRunnable = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_YT_FGS_START -> {
                if (!isValidInternalToken(intent.getStringExtra(EXTRA_INTERNAL_TOKEN))) {
                    return START_NOT_STICKY
                }
                val title = intent.getStringExtra(EXTRA_YT_TITLE).orEmpty().ifBlank { "Streaming World" }
                val artist = intent.getStringExtra(EXTRA_YT_ARTIST).orEmpty()
                startYtForegroundSession(title, artist)
                return START_NOT_STICKY
            }
            ACTION_YT_FGS_STOP -> {
                if (!isValidInternalToken(intent.getStringExtra(EXTRA_INTERNAL_TOKEN))) {
                    return START_NOT_STICKY
                }
                stopYtForegroundSession(removeNotification = true)
                return START_NOT_STICKY
            }
        }
        if (intent?.action == ACTION_RESUME_BLUETOOTH) {
            val p = exoPlayer
            if (p != null && !p.isPlaying && p.mediaItemCount > 0 && sessionStore.isBluetoothAutoResumeEnabled()) {
                sessionStore.setWasPlayingBeforeBtDisconnect(false)
                p.play()
            }
        }
        if (com.prathyushin.musicgallery.webshield.YtClientExternalControlBus.handleWidgetAction(intent?.action)) {
            return super.onStartCommand(intent, flags, startId)
        }
        val player = exoPlayer
        when (intent?.action) {
            WidgetUpdater.ACTION_TOGGLE_PLAY -> if (player != null) {
                if (player.isPlaying) player.pause() else player.play()
            }
            WidgetUpdater.ACTION_NEXT -> player?.seekToNextMediaItem()
            WidgetUpdater.ACTION_PREV -> player?.seekToPreviousMediaItem()
            WidgetUpdater.ACTION_TOGGLE_FAVORITE -> {
                val trackId = player?.currentMediaItem?.mediaId?.toLongOrNull()
                if (trackId != null) {
                    database.toggleFavorite(trackId)
                    refreshCustomLayout()
                    updateHomeWidgets()
                }
            }
            WidgetUpdater.ACTION_CYCLE_REPEAT -> if (player != null) {
                player.repeatMode = when (player.repeatMode) {
                    Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                    Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                    else -> Player.REPEAT_MODE_OFF
                }
                refreshCustomLayout()
                updateHomeWidgets()
            }
            WidgetUpdater.ACTION_AMBIENT_RAIN -> toggleAmbientFromWidget(AmbientSoundMode.MONSOON_RAIN)
            WidgetUpdater.ACTION_AMBIENT_OCEAN -> toggleAmbientFromWidget(AmbientSoundMode.OCEAN_WAVES)
            WidgetUpdater.ACTION_AMBIENT_FIRE -> toggleAmbientFromWidget(AmbientSoundMode.FIREPLACE)
            WidgetUpdater.ACTION_AMBIENT_FOCUS -> toggleAmbientFromWidget(AmbientSoundMode.BROWN_NOISE)
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun toggleAmbientFromWidget(mode: AmbientSoundMode) {
        val next = if (AmbientSoundscapeEngine.mode.value == mode) AmbientSoundMode.OFF else mode
        AmbientSoundscapeEngine.setMode(next)
        updateHomeWidgets()
    }

    private fun updateHomeWidgets() {
        val player = exoPlayer ?: return
        val item = player.currentMediaItem
        val meta = item?.mediaMetadata
        val title = meta?.title?.toString()?.takeIf { it.isNotBlank() } ?: "Music Gallery"
        val artist = meta?.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Tap to play offline library"
        val isPlaying = player.isPlaying
        val positionMs = player.currentPosition.coerceAtLeast(0L)
        val durationMs = player.duration.coerceAtLeast(0L)
        val currentId = item?.mediaId?.toLongOrNull()
        val isFav = currentId != null && currentId in database.getFavoriteIds()
        val upNext = buildList {
            val curIdx = player.currentMediaItemIndex
            val count = player.mediaItemCount
            for (offset in 1..3) {
                val idx = curIdx + offset
                if (idx in 0 until count) {
                    val t = player.getMediaItemAt(idx).mediaMetadata.title?.toString()
                    if (!t.isNullOrBlank()) add(t)
                }
            }
        }
        val artUri = meta?.artworkUri

        if (artUri != null) {
            bitmapExecutor?.execute {
                val bmp = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        contentResolver.loadThumbnail(artUri, Size(256, 256), null)
                    } else {
                        contentResolver.openInputStream(artUri)?.use { BitmapFactory.decodeStream(it) }
                    }
                }.getOrNull()
                val accent = if (bmp != null) {
                    runCatching {
                        val p = androidx.palette.graphics.Palette.from(bmp).generate()
                        p.getVibrantColor(p.getLightVibrantColor(android.graphics.Color.rgb(55, 129, 252)))
                    }.getOrDefault(android.graphics.Color.rgb(55, 129, 252))
                } else android.graphics.Color.rgb(55, 129, 252)
                mainHandler.post {
                    WidgetUpdater.publishSnapshot(
                        context = applicationContext,
                        newSnapshot = WidgetPlaybackSnapshot(
                            title = title,
                            artist = artist,
                            isPlaying = isPlaying,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            isFavorite = isFav,
                            upNextTitles = upNext,
                            artwork = bmp,
                            accentColor = accent
                        )
                    )
                }
            }
        } else {
            WidgetUpdater.publishSnapshot(
                context = applicationContext,
                newSnapshot = WidgetPlaybackSnapshot(
                    title = title,
                    artist = artist,
                    isPlaying = isPlaying,
                    positionMs = positionMs,
                    durationMs = durationMs,
                    isFavorite = isFav,
                    upNextTitles = upNext,
                    artwork = null
                )
            )
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    private fun findNextPlayableOfflineIndex(player: ExoPlayer): Int? {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager
        val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
        val hasNetwork = caps?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        if (hasNetwork) return null
        val start = (player.currentMediaItemIndex + 1).coerceAtLeast(0)
        for (i in start until player.mediaItemCount) {
            val item = player.getMediaItemAt(i)
            val uri = item.localConfiguration?.uri ?: continue
            val scheme = uri.scheme?.lowercase().orEmpty()
            val isLocal = scheme == "content" || scheme == "file" || scheme.isEmpty()
            val key = item.localConfiguration?.customCacheKey?.takeIf { it.isNotBlank() } ?: item.mediaId
            if (isLocal || DualAudioCacheManager.isTrackCached(applicationContext, key)) {
                return i
            }
        }
        return null
    }

    override fun onDestroy() {
        ActivePlaybackSignal.update(false, System.currentTimeMillis())
        stopYtForegroundSession(removeNotification = true)
        stopCrossfadeMonitor()
        audioDeviceCallback?.let { cb -> runCatching { audioManager?.unregisterAudioDeviceCallback(cb) } }
        audioDeviceCallback = null
        lockScreenReceiver?.let { r -> runCatching { unregisterReceiver(r) } }
        lockScreenReceiver = null
        PlaybackTelemetryBus.reset()
        runCatching { preloadCoordinator?.cancelPendingPrefetch() }
        preloadCoordinator = null
        effectsEngine.release()
        hapticsEngine.release()
        if (Build.VERSION.SDK_INT >= 35) {
            runCatching { Api35LoudnessBridge.close(loudnessCodecController) }
        }
        loudnessCodecController = null
        mediaSession?.run {
            runCatching { player.release() }
            runCatching { release() }
        }
        mediaSession = null
        exoPlayer = null
        DualAudioCacheManager.release()
        bitmapExecutor?.shutdownNow()
        bitmapExecutor = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun publishLiveAudioStats(player: ExoPlayer) {
        val stats = AudioStatsExtractor.fromExoFormat(
            format = player.audioFormat,
            fallbackMimeType = player.currentMediaItem?.localConfiguration?.mimeType
        )
        PlaybackTelemetryBus.updateAudioStats(stats)
    }

    private inner class ScopedArtworkBitmapLoader(
        private val executor: ListeningExecutorService
    ) : BitmapLoader {
        private val artworkCache = android.util.LruCache<String, Bitmap>(8)

        override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

        override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
            return executor.submit<Bitmap> {
                BitmapFactory.decodeByteArray(data, 0, data.size)
                    ?: error("Failed to decode artwork bytes")
            }
        }

        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
            val cacheKey = uri.toString()
            artworkCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) {
                    return com.google.common.util.concurrent.Futures.immediateFuture(cached)
                }
            }
            return executor.submit<Bitmap> {
                val scheme = uri.scheme?.lowercase().orEmpty()
                val loaded: Bitmap = when (scheme) {
                    "http", "https" -> {
                        val conn = (URL(uri.toString()).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 8_000
                            readTimeout = 8_000
                            instanceFollowRedirects = true
                            setRequestProperty("User-Agent", AppVersion.USER_AGENT)
                        }
                        try {
                            conn.inputStream.use { stream ->
                                BitmapFactory.decodeStream(stream)
                            } ?: error("Failed to decode remote artwork")
                        } finally {
                            conn.disconnect()
                        }
                    }
                    "file" -> {
                        val path = uri.path ?: error("Missing file path for artwork")
                        BitmapFactory.decodeFile(path)
                            ?: extractEmbeddedArtwork(uri)
                            ?: error("Failed to decode file artwork")
                    }
                    else -> {
                        val highResThumb = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            runCatching {
                                contentResolver.loadThumbnail(uri, Size(1024, 1024), null)
                            }.getOrNull()
                        } else {
                            null
                        }
                        highResThumb
                            ?: runCatching {
                                contentResolver.openInputStream(uri)?.use { stream ->
                                    BitmapFactory.decodeStream(stream)
                                }
                            }.getOrNull()
                            ?: extractEmbeddedArtwork(uri)
                            ?: error("Failed to load local artwork")
                    }
                }
                artworkCache.put(cacheKey, loaded)
                loaded
            }
        }

        private fun extractEmbeddedArtwork(uri: Uri): Bitmap? {
            return runCatching {
                val mmr = android.media.MediaMetadataRetriever()
                try {
                    mmr.setDataSource(applicationContext, uri)
                    val pic = mmr.embeddedPicture ?: return@runCatching null
                    BitmapFactory.decodeByteArray(pic, 0, pic.size)
                } finally {
                    runCatching { mmr.release() }
                }
            }.getOrNull()
        }
    }

    private fun ensurePublicPlaybackChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.playback_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Lock-screen and notification media playback controls"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun registerLockScreenReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        val player = exoPlayer ?: return
                        // Tier-2 BAL-compliant auto-launch: strictly opt-in and gated on SYSTEM_ALERT_WINDOW
                        val canOverlay = Settings.canDrawOverlays(this@MusicPlaybackService)
                        if (player.isPlaying && sessionStore.isLockScreenAutoLaunchEnabled() && canOverlay) {
                            runCatching {
                                val lockIntent = Intent(this@MusicPlaybackService, LockScreenPlayerActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                                        Intent.FLAG_ACTIVITY_NO_ANIMATION
                                }
                                startActivity(lockIntent)
                            }
                        }
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        sendBroadcast(
                            Intent(ACTION_DISMISS_LOCK_SCREEN_PLAYER).setPackage(packageName)
                        )
                    }
                }
            }
        }
        lockScreenReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }


    /**
     * Wraps ExoPlayer with ForwardingSimpleBasePlayer so podcast episodes cleanly filter
     * COMMAND_SEEK_TO_PREVIOUS / COMMAND_SEEK_TO_NEXT out of available commands and
     * onAvailableCommandsChanged, allowing SLOT_BACK (Rewind 15s) & SLOT_FORWARD (Forward 30s)
     * to render reliably across Pixel, Samsung One UI, and OxygenOS 15/16.
     */
    private inner class DualSpaceForwardingPlayer(player: Player) : ForwardingSimpleBasePlayer(player) {
        override fun getState(): State {
            val base = super.getState()
            val isPodcast = isPodcastMediaItem(player.currentMediaItem)
            if (!isPodcast) return base
            val filtered = base.availableCommands.buildUpon()
                .remove(Player.COMMAND_SEEK_TO_PREVIOUS)
                .remove(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                .remove(Player.COMMAND_SEEK_TO_NEXT)
                .remove(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                .build()
            return base.buildUpon()
                .setAvailableCommands(filtered)
                .build()
        }
    }

    private fun startYtForegroundSession(title: String, artist: String) {
        // NOTE: Do NOT request AudioManager.AUDIOFOCUS_GAIN here.
        // Chromium WebView natively acquires and manages its own Android AudioFocus for <video>/<audio>.
        // Requesting a second AUDIOFOCUS_GAIN in the same process steals focus from WebView and causes
        // a rapid 1-5ms play -> pause -> play oscillation loop.
        val openIntent = Intent(this, com.prathyushin.musicgallery.MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_NOW_PLAYING, true)
        }
        val contentPi = PendingIntent.getActivity(
            this,
            44212,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = androidx.core.app.NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(com.prathyushin.musicgallery.R.drawable.ic_music_notification)
            .setContentTitle(title)
            .setContentText(artist.ifBlank { "Streaming audio active" })
            .setContentIntent(contentPi)
            .setOngoing(true)
            .setSilent(true)
            .setVisibility(androidx.core.app.NotificationCompat.VISIBILITY_PUBLIC)
            .setCategory(androidx.core.app.NotificationCompat.CATEGORY_TRANSPORT)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    YT_FGS_NOTIFICATION_ID,
                    notif,
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
                )
            } else {
                startForeground(YT_FGS_NOTIFICATION_ID, notif)
            }
            ytFgsActive = true
        }
        acquireStreamingLocks()
    }

    private fun acquireStreamingLocks() {
        runCatching {
            if (streamingWakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                streamingWakeLock = pm?.newWakeLock(
                    PowerManager.PARTIAL_WAKE_LOCK,
                    "MusicGallery:StreamingSandboxWakeLock"
                )?.apply { setReferenceCounted(false) }
            }
            if (streamingWakeLock?.isHeld != true) {
                // 4-hour safety cap so a lock can never leak indefinitely
                streamingWakeLock?.acquire(4L * 60L * 60L * 1000L)
            }
        }
        runCatching {
            if (streamingWifiLock == null) {
                val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    WifiManager.WIFI_MODE_FULL_LOW_LATENCY
                } else {
                    @Suppress("DEPRECATION")
                    WifiManager.WIFI_MODE_FULL_HIGH_PERF
                }
                streamingWifiLock = wm?.createWifiLock(mode, "MusicGallery:StreamingSandboxWifiLock")
                    ?.apply { setReferenceCounted(false) }
            }
            if (streamingWifiLock?.isHeld != true) {
                streamingWifiLock?.acquire()
            }
        }
    }

    private fun releaseStreamingLocks() {
        runCatching {
            if (streamingWakeLock?.isHeld == true) streamingWakeLock?.release()
        }
        runCatching {
            if (streamingWifiLock?.isHeld == true) streamingWifiLock?.release()
        }
    }

    private fun stopYtForegroundSession(removeNotification: Boolean = true) {
        releaseStreamingLocks()
        if (ytFgsActive) {
            ytFgsActive = false
            if (exoPlayer?.isPlaying != true) {
                runCatching {
                    stopForeground(
                        if (removeNotification) STOP_FOREGROUND_REMOVE else STOP_FOREGROUND_DETACH
                    )
                }
            }
        }
    }

    companion object {
        const val ACTION_RESUME_BLUETOOTH = "com.prathyushin.musicgallery.ACTION_RESUME_BLUETOOTH"
        const val ACTION_YT_FGS_START = "com.prathyushin.musicgallery.ACTION_YT_FGS_START"
        const val ACTION_YT_FGS_STOP = "com.prathyushin.musicgallery.ACTION_YT_FGS_STOP"
        const val EXTRA_YT_TITLE = "extra_yt_title"
        const val EXTRA_YT_ARTIST = "extra_yt_artist"
        const val EXTRA_INTERNAL_TOKEN = "extra_internal_token"

        // Process-local cryptographic token preventing external apps from forging FGS/WakeLock intents
        internal val INTERNAL_AUTH_TOKEN: String = ByteArray(24).also {
            java.security.SecureRandom().nextBytes(it)
        }.joinToString("") { "%02x".format(it) }

        internal fun isValidInternalToken(candidate: String?): Boolean {
            if (candidate.isNullOrBlank()) return false
            return java.security.MessageDigest.isEqual(
                candidate.toByteArray(Charsets.UTF_8),
                INTERNAL_AUTH_TOKEN.toByteArray(Charsets.UTF_8)
            )
        }
        private const val YT_FGS_NOTIFICATION_ID = 44211
        const val CHANNEL_ID = "music_gallery_playback"
        const val EXTRA_OPEN_NOW_PLAYING = "com.prathyushin.musicgallery.OPEN_NOW_PLAYING"
        const val ACTION_DISMISS_LOCK_SCREEN_PLAYER = "com.prathyushin.musicgallery.DISMISS_LOCK_SCREEN_PLAYER"

        const val CMD_TOGGLE_FAVORITE = "com.prathyushin.musicgallery.CMD_TOGGLE_FAVORITE"
        const val CMD_TOGGLE_SHUFFLE = "com.prathyushin.musicgallery.CMD_TOGGLE_SHUFFLE"
        const val CMD_CYCLE_REPEAT = "com.prathyushin.musicgallery.CMD_CYCLE_REPEAT"
        const val CMD_START_DRIVE_RADIO = "com.prathyushin.musicgallery.CMD_START_DRIVE_RADIO"
        const val CMD_SET_EQ_ENABLED = "com.prathyushin.musicgallery.CMD_SET_EQ_ENABLED"
        const val CMD_SET_EQ_BAND = "com.prathyushin.musicgallery.CMD_SET_EQ_BAND"
        const val CMD_SET_EQ_PRESET = "com.prathyushin.musicgallery.CMD_SET_EQ_PRESET"
        const val CMD_SET_BASS_BOOST = "com.prathyushin.musicgallery.CMD_SET_BASS_BOOST"
        const val CMD_SET_VIRTUALIZER = "com.prathyushin.musicgallery.CMD_SET_VIRTUALIZER"
        const val CMD_SET_CROSSFADE = "com.prathyushin.musicgallery.CMD_SET_CROSSFADE"
        const val CMD_SET_SKIP_SILENCE = "com.prathyushin.musicgallery.CMD_SET_SKIP_SILENCE"
        const val CMD_SET_MUSIC_HAPTICS = "com.prathyushin.musicgallery.CMD_SET_MUSIC_HAPTICS"
        const val CMD_PODCAST_REWIND_15 = "com.prathyushin.musicgallery.CMD_PODCAST_REWIND_15"
        const val CMD_PODCAST_FORWARD_30 = "com.prathyushin.musicgallery.CMD_PODCAST_FORWARD_30"
        const val CMD_PODCAST_CYCLE_SPEED = "com.prathyushin.musicgallery.CMD_PODCAST_CYCLE_SPEED"

        const val ARG_ENABLED = "enabled"
        const val ARG_BAND_INDEX = "band_index"
        const val ARG_LEVEL_MB = "level_mb"
        const val ARG_PRESET_INDEX = "preset_index"
        const val ARG_STRENGTH = "strength"
        const val ARG_SECONDS = "seconds"
    }
}


@androidx.annotation.RequiresApi(35)
private object Api35LoudnessBridge {
    fun create(audioSessionId: Int): Any = android.media.LoudnessCodecController.create(audioSessionId)
    fun close(controller: Any?) {
        (controller as? android.media.LoudnessCodecController)?.close()
    }
}
