package com.prathyushin.musicgallery.webshield

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.palette.graphics.Palette
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.R
import com.prathyushin.musicgallery.playback.MusicPlaybackService
import com.prathyushin.musicgallery.widget.WidgetPlaybackSnapshot
import com.prathyushin.musicgallery.widget.WidgetUpdater
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors

/**
 * Lightweight control hook bus allowing Android Home Screen Widgets (whose PendingIntents
 * target [MusicPlaybackService]) to seamlessly control active YT Client playback when YT Client
 * is the active audio engine.
 */
object YtClientExternalControlBus {
    interface Listener {
        fun isYtPlaybackActive(): Boolean
        fun onPause()
        fun onTogglePlayPause()
        fun onNext()
        fun onPrevious()
        fun onToggleFavorite()
    }

    @Volatile
    var listener: Listener? = null

    @Volatile
    var jioSaavnListener: Listener? = null

    fun handleWidgetAction(action: String?): Boolean {
        val target = when {
            jioSaavnListener?.isYtPlaybackActive() == true -> jioSaavnListener
            listener?.isYtPlaybackActive() == true -> listener
            else -> null
        } ?: return false
        return when (action) {
            WidgetUpdater.ACTION_TOGGLE_PLAY -> {
                target.onTogglePlayPause()
                true
            }
            WidgetUpdater.ACTION_NEXT -> {
                target.onNext()
                true
            }
            WidgetUpdater.ACTION_PREV -> {
                target.onPrevious()
                true
            }
            WidgetUpdater.ACTION_TOGGLE_FAVORITE -> {
                target.onToggleFavorite()
                true
            }
            else -> false
        }
    }
}

/**
 * Bridges YT Client playback into Android's native system media surfaces:
 * 1. Lock Screen Media Controls & Notification Shade rich media card (`MediaSession` + `Notification.MediaStyle`)
 * 2. Bluetooth / Headset hardware media button callbacks (Play/Pause/Next/Previous/Seek)
 * 3. MusicGallery Home Screen Widgets (`WidgetUpdater.publishSnapshot`)
 */
class YtClientMediaNotificationBridge(
    context: Context,
    private val onPlay: () -> Unit,
    private val onPause: () -> Unit,
    private val onTogglePlayPause: () -> Unit,
    private val onNext: () -> Unit,
    private val onPrevious: () -> Unit,
    private val onSeekTo: (Long) -> Unit,
    private val onStop: () -> Unit
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val artworkExecutor = Executors.newSingleThreadExecutor()
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    private var mediaSession: MediaSession? = null
    private var receiverRegistered = false
    private var cachedArtworkUrl: String? = null
    private var cachedArtworkBitmap: Bitmap? = null
    private var cachedAccentColor: Int = Color.rgb(55, 129, 252)
    private var lastPublishedStateKey: String = ""
    private var fgsRunning: Boolean = false

    private val actionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PREV -> mainHandler.post { onPrevious() }
                ACTION_PLAY_PAUSE -> mainHandler.post { onTogglePlayPause() }
                ACTION_NEXT -> mainHandler.post { onNext() }
                ACTION_STOP -> mainHandler.post { onStop() }
            }
        }
    }

    init {
        ensureNotificationChannel()
        initMediaSession()
        registerActionReceiver()
    }

    private fun ensureNotificationChannel() {
        val nm = notificationManager ?: return
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Now Playing (Online)",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Lock screen and notification playback controls for online streaming"
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun initMediaSession() {
        val session = MediaSession(appContext, "MusicGalleryYtClientSession")
        session.setCallback(object : MediaSession.Callback() {
            override fun onPlay() {
                mainHandler.post { this@YtClientMediaNotificationBridge.onPlay() }
            }

            override fun onPause() {
                mainHandler.post { this@YtClientMediaNotificationBridge.onPause() }
            }

            override fun onSkipToNext() {
                mainHandler.post { this@YtClientMediaNotificationBridge.onNext() }
            }

            override fun onSkipToPrevious() {
                mainHandler.post { this@YtClientMediaNotificationBridge.onPrevious() }
            }

            override fun onSeekTo(pos: Long) {
                mainHandler.post { this@YtClientMediaNotificationBridge.onSeekTo(pos.coerceAtLeast(0L)) }
            }

            override fun onStop() {
                mainHandler.post { this@YtClientMediaNotificationBridge.onStop() }
            }
        })
        mediaSession = session
    }

    private fun registerActionReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_PREV)
            addAction(ACTION_PLAY_PAUSE)
            addAction(ACTION_NEXT)
            addAction(ACTION_STOP)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(actionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(actionReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    fun update(
        track: YtClientTrack?,
        isPlaying: Boolean,
        isBuffering: Boolean,
        positionMs: Long,
        durationMs: Long,
        isFavorite: Boolean,
        upNextTitles: List<String>,
        keepForegroundAlive: Boolean = false
    ) {
        if (track == null) {
            clear()
            return
        }

        syncForegroundService(
            shouldRun = isPlaying || isBuffering || keepForegroundAlive,
            title = track.title,
            artist = track.artist
        )

        val session = mediaSession ?: return
        if (!session.isActive) {
            session.isActive = true
        }

        // Load artwork asynchronously whenever track artwork URL changes
        val artUrl = track.artworkUrl
        if (artUrl.isNotBlank() && artUrl != cachedArtworkUrl) {
            cachedArtworkUrl = artUrl
            cachedArtworkBitmap = null
            artworkExecutor.execute {
                val bmp = fetchArtworkBitmap(artUrl)
                if (bmp != null && cachedArtworkUrl == artUrl) {
                    cachedArtworkBitmap = bmp
                    cachedAccentColor = runCatching {
                        val p = Palette.from(bmp).generate()
                        p.getVibrantColor(p.getLightVibrantColor(Color.rgb(55, 129, 252)))
                    }.getOrDefault(Color.rgb(55, 129, 252))
                    mainHandler.post {
                        publishMediaSessionAndNotification(
                            session = session,
                            track = track,
                            isPlaying = isPlaying,
                            isBuffering = isBuffering,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            isFavorite = isFavorite,
                            upNextTitles = upNextTitles,
                            artwork = bmp,
                            accentColor = cachedAccentColor
                        )
                    }
                }
            }
        }

        val posBucket = positionMs / 2000L
        val stateKey = "${track.videoId}|$isPlaying|$isBuffering|$posBucket|$durationMs|$isFavorite"
        if (stateKey == lastPublishedStateKey) return
        lastPublishedStateKey = stateKey

        publishMediaSessionAndNotification(
            session = session,
            track = track,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            positionMs = positionMs,
            durationMs = durationMs,
            isFavorite = isFavorite,
            upNextTitles = upNextTitles,
            artwork = cachedArtworkBitmap,
            accentColor = cachedAccentColor
        )
    }

    private fun publishMediaSessionAndNotification(
        session: MediaSession,
        track: YtClientTrack,
        isPlaying: Boolean,
        isBuffering: Boolean,
        positionMs: Long,
        durationMs: Long,
        isFavorite: Boolean,
        upNextTitles: List<String>,
        artwork: Bitmap?,
        accentColor: Int
    ) {
        val safeDur = durationMs.coerceAtLeast(track.durationSec * 1000L)
        val metaBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_MEDIA_ID, track.videoId)
            .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist.ifBlank { "YouTube Music" })
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "YouTube Music")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, safeDur)
        if (artwork != null) {
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, artwork)
        }
        session.setMetadata(metaBuilder.build())

        val pbState = when {
            isBuffering -> PlaybackState.STATE_BUFFERING
            isPlaying -> PlaybackState.STATE_PLAYING
            else -> PlaybackState.STATE_PAUSED
        }
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS or
            PlaybackState.ACTION_SEEK_TO or
            PlaybackState.ACTION_STOP

        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(pbState, positionMs.coerceAtLeast(0L), if (isPlaying) 1.0f else 0.0f)
                .build()
        )

        // Post Android Notification.MediaStyle card (appears on Lock Screen & Notification Shade)
        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(MusicPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
        }
        val contentPi = PendingIntent.getActivity(
            appContext,
            REQ_OPEN,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val prevAction = Notification.Action.Builder(
            Icon.createWithResource(appContext, android.R.drawable.ic_media_previous),
            "Previous",
            broadcastPi(ACTION_PREV, REQ_PREV)
        ).build()
        val playPauseAction = Notification.Action.Builder(
            Icon.createWithResource(
                appContext,
                if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            ),
            if (isPlaying) "Pause" else "Play",
            broadcastPi(ACTION_PLAY_PAUSE, REQ_PLAY_PAUSE)
        ).build()
        val nextAction = Notification.Action.Builder(
            Icon.createWithResource(appContext, android.R.drawable.ic_media_next),
            "Next",
            broadcastPi(ACTION_NEXT, REQ_NEXT)
        ).build()

        val notifBuilder = Notification.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_music_notification)
            .setContentTitle(track.title)
            .setContentText("${track.artist.ifBlank { "YouTube Music" }} · YouTube Music")
            .setContentIntent(contentPi)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .addAction(prevAction)
            .addAction(playPauseAction)
            .addAction(nextAction)
            .setStyle(
                Notification.MediaStyle()
                    .setMediaSession(session.sessionToken)
                    .setShowActionsInCompactView(0, 1, 2)
            )
        if (artwork != null) {
            notifBuilder.setLargeIcon(artwork)
        }

        runCatching {
            notificationManager?.notify(NOTIFICATION_ID, notifBuilder.build())
        }

        // Sync MusicGallery Home Screen Widgets with the active YT Client track
        runCatching {
            WidgetUpdater.publishSnapshot(
                context = appContext,
                newSnapshot = WidgetPlaybackSnapshot(
                    title = track.title,
                    artist = track.artist.ifBlank { "YouTube Music" },
                    isPlaying = isPlaying,
                    positionMs = positionMs.coerceAtLeast(0L),
                    durationMs = safeDur,
                    isFavorite = isFavorite,
                    audioSpecLabel = "YT MUSIC",
                    upNextTitles = upNextTitles.take(3),
                    artwork = artwork,
                    accentColor = accentColor
                )
            )
        }
    }

    private fun broadcastPi(action: String, reqCode: Int): PendingIntent {
        val intent = Intent(action).setPackage(appContext.packageName)
        return PendingIntent.getBroadcast(
            appContext,
            reqCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun fetchArtworkBitmap(urlStr: String): Bitmap? = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000
            readTimeout = 6_000
            instanceFollowRedirects = true
        }
        conn.inputStream.use { stream ->
            val raw = BitmapFactory.decodeStream(stream) ?: return@use null
            val maxDim = 384
            if (raw.width > maxDim || raw.height > maxDim) {
                val scale = maxDim.toFloat() / maxOf(raw.width, raw.height).toFloat()
                val w = (raw.width * scale).toInt().coerceAtLeast(1)
                val h = (raw.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(raw, w, h, true)
                if (scaled !== raw) raw.recycle()
                scaled
            } else {
                raw
            }
        }
    }.getOrNull()

    private fun syncForegroundService(shouldRun: Boolean, title: String, artist: String) {
        if (shouldRun && !fgsRunning) {
            fgsRunning = true
            runCatching {
                val intent = Intent(appContext, MusicPlaybackService::class.java).apply {
                    action = MusicPlaybackService.ACTION_YT_FGS_START
                    putExtra(MusicPlaybackService.EXTRA_INTERNAL_TOKEN, MusicPlaybackService.INTERNAL_AUTH_TOKEN)
                    putExtra(MusicPlaybackService.EXTRA_YT_TITLE, title)
                    putExtra(MusicPlaybackService.EXTRA_YT_ARTIST, artist)
                }
                androidx.core.content.ContextCompat.startForegroundService(appContext, intent)
            }.onFailure { fgsRunning = false }
        } else if (!shouldRun && fgsRunning) {
            fgsRunning = false
            runCatching {
                val intent = Intent(appContext, MusicPlaybackService::class.java).apply {
                    action = MusicPlaybackService.ACTION_YT_FGS_STOP
                    putExtra(MusicPlaybackService.EXTRA_INTERNAL_TOKEN, MusicPlaybackService.INTERNAL_AUTH_TOKEN)
                }
                appContext.startService(intent)
            }
        }
    }

    fun clear() {
        syncForegroundService(shouldRun = false, title = "", artist = "")
        lastPublishedStateKey = ""
        runCatching { mediaSession?.isActive = false }
        runCatching { notificationManager?.cancel(NOTIFICATION_ID) }
    }

    fun release() {
        clear()
        if (receiverRegistered) {
            runCatching { appContext.unregisterReceiver(actionReceiver) }
            receiverRegistered = false
        }
        runCatching { mediaSession?.release() }
        mediaSession = null
        artworkExecutor.shutdownNow()
    }

    companion object {
        private const val CHANNEL_ID = "music_gallery_yt_playback"
        private const val NOTIFICATION_ID = 44210
        private const val ACTION_PREV = "com.prathyushin.musicgallery.yt.ACTION_PREV"
        private const val ACTION_PLAY_PAUSE = "com.prathyushin.musicgallery.yt.ACTION_PLAY_PAUSE"
        private const val ACTION_NEXT = "com.prathyushin.musicgallery.yt.ACTION_NEXT"
        private const val ACTION_STOP = "com.prathyushin.musicgallery.yt.ACTION_STOP"
        private const val REQ_OPEN = 44201
        private const val REQ_PREV = 44202
        private const val REQ_PLAY_PAUSE = 44203
        private const val REQ_NEXT = 44204
    }
}
