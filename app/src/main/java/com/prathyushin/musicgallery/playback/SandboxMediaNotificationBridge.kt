package com.prathyushin.musicgallery.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.R
import com.prathyushin.musicgallery.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

/**
 * Publishes active Web Sandbox playback to Android's native Lock Screen, Media Notification
 * Player, and hardware/Bluetooth media controls using `android.media.session.MediaSession`
 * + `Notification.MediaStyle`. Automatically clears when Media3 takes over.
 */
class SandboxMediaNotificationBridge(
    private val context: Context,
    private val onPlayPause: () -> Unit,
    private val onNext: () -> Unit,
    private val onPrevious: () -> Unit
) {
    private val appContext = context.applicationContext
    private val notifManager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var mediaSession: MediaSession? = null
    private var lastTrackId: Long? = null
    private var cachedArtworkUrl: String? = null
    private var cachedBitmap: Bitmap? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = notifManager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "YouTube Sandbox Playback",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Lock screen and notification media controls for Web Sandbox"
                    setShowBadge(false)
                    lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                }
                notifManager.createNotificationChannel(ch)
            }
        }
    }

    private fun ensureSession(): MediaSession {
        mediaSession?.let { return it }
        val session = MediaSession(appContext, "MusicGallerySandboxSession").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() {
                    onPlayPause()
                }

                override fun onPause() {
                    onPlayPause()
                }

                override fun onSkipToNext() {
                    onNext()
                }

                override fun onSkipToPrevious() {
                    onPrevious()
                }
            })
            isActive = true
        }
        mediaSession = session
        return session
    }

    fun update(
        track: Track,
        isPlaying: Boolean,
        positionMs: Long,
        durationMs: Long
    ) {
        ensureChannel()
        val session = ensureSession()
        session.isActive = true

        val stateCode = if (isPlaying) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED
        val actions = PlaybackState.ACTION_PLAY or
            PlaybackState.ACTION_PAUSE or
            PlaybackState.ACTION_PLAY_PAUSE or
            PlaybackState.ACTION_SKIP_TO_NEXT or
            PlaybackState.ACTION_SKIP_TO_PREVIOUS

        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(actions)
                .setState(stateCode, positionMs.coerceAtLeast(0L), if (isPlaying) 1f else 0f)
                .build()
        )

        val artworkUrl = track.artworkUri.orEmpty().trim()
        val artBitmap = if (artworkUrl == cachedArtworkUrl) cachedBitmap else null

        postMetadataAndNotification(session, track, isPlaying, durationMs, artBitmap)

        if (artworkUrl.startsWith("https://") && artworkUrl != cachedArtworkUrl) {
            cachedArtworkUrl = artworkUrl
            cachedBitmap = null
            lastTrackId = track.id
            scope.launch {
                val loaded = fetchArtworkBitmap(artworkUrl)
                if (loaded != null && cachedArtworkUrl == artworkUrl) {
                    cachedBitmap = loaded
                    val activeSession = mediaSession ?: return@launch
                    if (activeSession.isActive) {
                        postMetadataAndNotification(activeSession, track, isPlaying, durationMs, loaded)
                    }
                }
            }
        }
    }

    private fun postMetadataAndNotification(
        session: MediaSession,
        track: Track,
        isPlaying: Boolean,
        durationMs: Long,
        artwork: Bitmap?
    ) {
        val metaBuilder = MediaMetadata.Builder()
            .putString(MediaMetadata.METADATA_KEY_TITLE, track.title)
            .putString(MediaMetadata.METADATA_KEY_ARTIST, track.artist)
            .putString(MediaMetadata.METADATA_KEY_ALBUM, "YouTube Sandbox")
            .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs.coerceAtLeast(0L))
        if (artwork != null) {
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, artwork)
            metaBuilder.putBitmap(MediaMetadata.METADATA_KEY_ART, artwork)
        }
        session.setMetadata(metaBuilder.build())

        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            appContext,
            701,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val mediaStyle = Notification.MediaStyle()
            .setMediaSession(session.sessionToken)

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(appContext, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(appContext)
        }

        builder
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(track.title)
            .setContentText(track.artist)
            .setSubText("YouTube Sandbox")
            .setContentIntent(contentPending)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setStyle(mediaStyle)
        if (artwork != null) {
            builder.setLargeIcon(artwork)
        }

        runCatching {
            notifManager.notify(NOTIFICATION_ID, builder.build())
        }
    }

    fun clear() {
        runCatching { notifManager.cancel(NOTIFICATION_ID) }
        runCatching { mediaSession?.isActive = false }
    }

    fun release() {
        clear()
        runCatching { mediaSession?.release() }
        mediaSession = null
    }

    private fun fetchArtworkBitmap(url: String): Bitmap? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 5_000
            readTimeout = 5_000
            instanceFollowRedirects = true
        }
        try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.use { BitmapFactory.decodeStream(it) }
            } else null
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    companion object {
        private const val CHANNEL_ID = "mg_sandbox_playback"
        private const val NOTIFICATION_ID = 70042
    }
}
