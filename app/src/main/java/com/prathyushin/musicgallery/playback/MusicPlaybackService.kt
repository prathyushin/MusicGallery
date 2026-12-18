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
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Size
import androidx.annotation.OptIn
import android.media.LoudnessCodecController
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
import com.prathyushin.musicgallery.AppVersion
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.R
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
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
    private var bitmapExecutor: ListeningExecutorService? = null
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

    @Volatile
    private var latestTeePeakAmplitude: Float = 0f

    @Volatile
    private var latestIcyTitle: String? = null

    override fun onCreate() {
        super.onCreate()
        database = MusicGalleryDatabase(applicationContext)
        smartQueueDb = SmartQueueDatabase(applicationContext)
        sessionStore = SessionStore(applicationContext)
        val executor = MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(2))
        bitmapExecutor = executor

        val teeBufferSink = object : TeeAudioProcessor.AudioBufferSink {
            override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) = Unit
            override fun handleBuffer(buffer: ByteBuffer) {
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

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                    .setAudioProcessors(arrayOf(TeeAudioProcessor(teeBufferSink)))
                    .build()
            }
        }

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(AppVersion.USER_AGENT)
            .setConnectTimeoutMs(10_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(mapOf("Icy-MetaData" to "1"))

        val upstreamFactory = DefaultDataSource.Factory(applicationContext, httpFactory)
        val resolvingFactory = ResolvingDataSource.Factory(
            upstreamFactory,
            MgStreamUriResolver(applicationContext)
        )
        val cachedStreamFactory = DualAudioCacheManager.buildPlaybackCacheDataSourceFactory(
            applicationContext,
            resolvingFactory
        )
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
                /* bufferForPlaybackMs = */ 750,
                /* bufferForPlaybackAfterRebufferMs = */ 1_500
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
                        (loudnessCodecController as? LoudnessCodecController)?.close()
                        loudnessCodecController = LoudnessCodecController.create(audioSessionId)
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

            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                latestIcyTitle = null
                PlaybackTelemetryBus.updateIcyTitle(null)
                runCatching { refreshCustomLayout() }
                targetTrackVolume = computeNormalizedVolume(mediaItem?.mediaId?.toLongOrNull())
                fadeInIfNeeded(player)
                updateHomeWidgets()
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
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

            override fun onPlayerError(error: PlaybackException) {
                Log.e("MusicPlaybackService", "Playback error (${error.errorCodeName}): ${error.message}", error)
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
                    .add(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_EQ_ENABLED, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_EQ_BAND, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_EQ_PRESET, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_BASS_BOOST, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_VIRTUALIZER, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_CROSSFADE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_SKIP_SILENCE, Bundle.EMPTY))
                    .add(SessionCommand(CMD_SET_MUSIC_HAPTICS, Bundle.EMPTY))
                    .build()

                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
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
                        val trackId = session.player.currentMediaItem?.mediaId?.toLongOrNull()
                        if (trackId != null) {
                            database.toggleFavorite(trackId)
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
                }
                return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                return Futures.immediateFuture(
                    LibraryResult.ofItem(AndroidAutoLibraryBrowser.rootItem(), params)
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
                val (tracks, favs, playlists) = AndroidAutoLibraryBrowser.loadSnapshot(applicationContext, database)
                val all = AndroidAutoLibraryBrowser.getChildren(parentId, tracks, favs, playlists)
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
                val tracks = AndroidAutoLibraryBrowser.queryDeviceTracks(applicationContext)
                val count = AndroidAutoLibraryBrowser.search(query, tracks).size
                session.notifySearchResultChanged(browser, query, count, params)
                return Futures.immediateFuture(LibraryResult.ofVoid(params))
            }

            override fun onGetSearchResult(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                query: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val tracks = AndroidAutoLibraryBrowser.queryDeviceTracks(applicationContext)
                val results = AndroidAutoLibraryBrowser.search(query, tracks)
                val safePage = page.coerceAtLeast(0)
                val safeSize = pageSize.coerceIn(1, 50)
                val from = (safePage * safeSize).coerceAtMost(results.size)
                val to = (from + safeSize).coerceAtMost(results.size)
                return Futures.immediateFuture(
                    LibraryResult.ofItemList(ImmutableList.copyOf(results.subList(from, to)), params)
                )
            }

            override fun onAddMediaItems(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo,
                mediaItems: MutableList<MediaItem>
            ): ListenableFuture<MutableList<MediaItem>> {
                val tracks = AndroidAutoLibraryBrowser.queryDeviceTracks(applicationContext)
                val resolved = AndroidAutoLibraryBrowser.resolvePlayableItems(mediaItems, tracks).toMutableList()
                return Futures.immediateFuture(resolved)
            }
        }

        mediaSession = MediaLibrarySession.Builder(this, player, callback)
            .setSessionActivity(sessionActivity)
            .setBitmapLoader(ScopedArtworkBitmapLoader(executor))
            .build()

        refreshCustomLayout()

        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        audioManager = am
        val deviceCb = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                if (!sessionStore.isHeadsetAutoResumeEnabled()) return
                val isHeadsetOrBt = addedDevices.any { dev ->
                    dev.isSink && (
                        dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                            dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                            dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                            dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                                dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
                        )
                }
                if (isHeadsetOrBt) {
                    val p = exoPlayer ?: return
                    if (!p.isPlaying && p.mediaItemCount > 0) {
                        p.play()
                    }
                }
            }
        }
        audioDeviceCallback = deviceCb
        runCatching { am?.registerAudioDeviceCallback(deviceCb, mainHandler) }
        registerLockScreenReceiver()
    }

    private fun refreshCustomLayout() {
        val session = mediaSession ?: return
        val currentId = session.player.currentMediaItem?.mediaId?.toLongOrNull()
        val isFavorite = currentId != null && currentId in database.getFavoriteIds()

        val favButton = CommandButton.Builder()
            .setDisplayName(if (isFavorite) "Remove favorite" else "Add to favorites")
            .setIconResId(if (isFavorite) R.drawable.ic_notif_fav_on else R.drawable.ic_notif_fav_off)
            .setSessionCommand(SessionCommand(CMD_TOGGLE_FAVORITE, Bundle.EMPTY))
            .build()

        val repeatButton = CommandButton.Builder()
            .setDisplayName("Repeat")
            .setIconResId(R.drawable.ic_notif_repeat)
            .setSessionCommand(SessionCommand(CMD_CYCLE_REPEAT, Bundle.EMPTY))
            .build()

        session.setCustomLayout(ImmutableList.of(favButton, repeatButton))
    }

    private fun computeNormalizedVolume(trackId: Long?): Float {
        if (trackId == null || !sessionStore.isVolumeNormalizationEnabled()) return 1.0f
        val rms = runCatching { smartQueueDb.getTrackByMediaStoreId(trackId)?.rmsDb }.getOrNull()
        return VolumeNormalizer.computeGainForRmsDb(rms)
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
        val player = exoPlayer
        when (intent?.action) {
            WidgetUpdater.ACTION_TOGGLE_PLAY -> if (player != null) {
                if (player.isPlaying) player.pause() else player.play()
            }
            WidgetUpdater.ACTION_NEXT -> player?.seekToNextMediaItem()
            WidgetUpdater.ACTION_PREV -> player?.seekToPreviousMediaItem()
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun updateHomeWidgets() {
        val player = exoPlayer ?: return
        val item = player.currentMediaItem
        val meta = item?.mediaMetadata
        val title = meta?.title?.toString()
        val artist = meta?.artist?.toString()
        val isPlaying = player.isPlaying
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
                mainHandler.post {
                    WidgetUpdater.updateAll(applicationContext, title, artist, isPlaying, bmp)
                }
            }
        } else {
            WidgetUpdater.updateAll(applicationContext, title, artist, isPlaying, null)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        stopCrossfadeMonitor()
        audioDeviceCallback?.let { cb -> runCatching { audioManager?.unregisterAudioDeviceCallback(cb) } }
        audioDeviceCallback = null
        lockScreenReceiver?.let { r -> runCatching { unregisterReceiver(r) } }
        lockScreenReceiver = null
        PlaybackTelemetryBus.reset()
        DualAudioCacheManager.release()
        effectsEngine.release()
        hapticsEngine.release()
        if (Build.VERSION.SDK_INT >= 35) {
            runCatching { (loudnessCodecController as? LoudnessCodecController)?.close() }
        }
        loudnessCodecController = null
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        exoPlayer = null
        bitmapExecutor?.shutdownNow()
        bitmapExecutor = null
        super.onDestroy()
    }

    private inner class ScopedArtworkBitmapLoader(
        private val executor: ListeningExecutorService
    ) : BitmapLoader {
        override fun supportsMimeType(mimeType: String): Boolean = mimeType.startsWith("image/")

        override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> {
            return executor.submit<Bitmap> {
                BitmapFactory.decodeByteArray(data, 0, data.size)
                    ?: error("Failed to decode artwork bytes")
            }
        }

        override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
            return executor.submit<Bitmap> {
                val scheme = uri.scheme?.lowercase().orEmpty()
                if (scheme == "http" || scheme == "https") {
                    val conn = (URL(uri.toString()).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 8_000
                        readTimeout = 8_000
                    }
                    conn.inputStream.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    }?.also { conn.disconnect() } ?: error("Failed to decode remote artwork")
                } else {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        runCatching {
                            contentResolver.loadThumbnail(uri, Size(512, 512), null)
                        }.getOrNull()
                    } else {
                        null
                    } ?: contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream)
                    } ?: error("Failed to load local artwork")
                }
            }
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
                        if (player.isPlaying && sessionStore.isLockScreenPlayerEnabled()) {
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

    companion object {
        const val CHANNEL_ID = "music_gallery_playback"
        const val EXTRA_OPEN_NOW_PLAYING = "com.prathyushin.musicgallery.OPEN_NOW_PLAYING"
        const val ACTION_DISMISS_LOCK_SCREEN_PLAYER = "com.prathyushin.musicgallery.DISMISS_LOCK_SCREEN_PLAYER"

        const val CMD_TOGGLE_FAVORITE = "com.prathyushin.musicgallery.CMD_TOGGLE_FAVORITE"
        const val CMD_CYCLE_REPEAT = "com.prathyushin.musicgallery.CMD_CYCLE_REPEAT"
        const val CMD_SET_EQ_ENABLED = "com.prathyushin.musicgallery.CMD_SET_EQ_ENABLED"
        const val CMD_SET_EQ_BAND = "com.prathyushin.musicgallery.CMD_SET_EQ_BAND"
        const val CMD_SET_EQ_PRESET = "com.prathyushin.musicgallery.CMD_SET_EQ_PRESET"
        const val CMD_SET_BASS_BOOST = "com.prathyushin.musicgallery.CMD_SET_BASS_BOOST"
        const val CMD_SET_VIRTUALIZER = "com.prathyushin.musicgallery.CMD_SET_VIRTUALIZER"
        const val CMD_SET_CROSSFADE = "com.prathyushin.musicgallery.CMD_SET_CROSSFADE"
        const val CMD_SET_SKIP_SILENCE = "com.prathyushin.musicgallery.CMD_SET_SKIP_SILENCE"
        const val CMD_SET_MUSIC_HAPTICS = "com.prathyushin.musicgallery.CMD_SET_MUSIC_HAPTICS"

        const val ARG_ENABLED = "enabled"
        const val ARG_BAND_INDEX = "band_index"
        const val ARG_LEVEL_MB = "level_mb"
        const val ARG_PRESET_INDEX = "preset_index"
        const val ARG_STRENGTH = "strength"
        const val ARG_SECONDS = "seconds"
    }
}
