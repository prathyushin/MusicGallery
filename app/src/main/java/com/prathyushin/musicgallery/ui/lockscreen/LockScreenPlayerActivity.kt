package com.prathyushin.musicgallery.ui.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Size
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.playback.MusicPlaybackService
import com.prathyushin.musicgallery.playback.PlaybackTelemetryBus
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.MusicGalleryTheme
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.LiquidAuraBackground
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Full-screen Liquid Glass Lock Screen Player.
 * Appears over the device lock screen while music is playing (when enabled in Settings -> Playback)
 * and dismisses automatically on device unlock or swipe-up.
 */
class LockScreenPlayerActivity : ComponentActivity() {

    private var dismissReceiver: BroadcastReceiver? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }

        registerDismissReceiver()

        val customization = SessionStore(applicationContext).loadCustomization()

        setContent {
            MusicGalleryTheme(
                isLightMode = false,
                typographyConfig = customization.typographyConfig
            ) {
                LockScreenPlayerStage(
                    glassShaderPreset = customization.glassShaderPreset,
                    onDismiss = { finishWithoutAnimation() },
                    onOpenFullApp = {
                        val openIntent = Intent(this, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                            putExtra(MusicPlaybackService.EXTRA_OPEN_NOW_PLAYING, true)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            val km = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
                            if (km?.isKeyguardLocked == true) {
                                km.requestDismissKeyguard(this, object : KeyguardManager.KeyguardDismissCallback() {
                                    override fun onDismissSucceeded() {
                                        startActivity(openIntent)
                                        finishWithoutAnimation()
                                    }
                                })
                                return@LockScreenPlayerStage
                            }
                        }
                        startActivity(openIntent)
                        finishWithoutAnimation()
                    }
                )
            }
        }
    }

    private fun registerDismissReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_USER_PRESENT,
                    MusicPlaybackService.ACTION_DISMISS_LOCK_SCREEN_PLAYER -> finishWithoutAnimation()
                }
            }
        }
        dismissReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(MusicPlaybackService.ACTION_DISMISS_LOCK_SCREEN_PLAYER)
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun finishWithoutAnimation() {
        finish()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
    }

    override fun onDestroy() {
        dismissReceiver?.let { runCatching { unregisterReceiver(it) } }
        dismissReceiver = null
        super.onDestroy()
    }

    companion object {
        fun formatLockScreenTime(ms: Long): String {
            val totalSeconds = (ms.coerceAtLeast(0L) / 1000L)
            val minutes = totalSeconds / 60L
            val seconds = totalSeconds % 60L
            return String.format(Locale.US, "%d:%02d", minutes, seconds)
        }
    }
}

@Composable
private fun LockScreenPlayerStage(
    glassShaderPreset: com.prathyushin.musicgallery.data.GlassShaderPreset,
    onDismiss: () -> Unit,
    onOpenFullApp: () -> Unit
) {
    val context = LocalContext.current
    val audioEnergy by PlaybackTelemetryBus.livePeakAmplitude.collectAsState()

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var title by remember { mutableStateOf("Music Gallery") }
    var artist by remember { mutableStateOf("Ready to play") }
    var artworkUri by remember { mutableStateOf<Uri?>(null) }
    var currentTrackId by remember { mutableStateOf<Long?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isFavorite by remember { mutableStateOf(false) }
    var artworkBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var palette by remember { mutableStateOf(ArtworkPalette.Default) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    var clockText by remember { mutableStateOf("") }
    var dateText by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val timeFmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        val dateFmt = SimpleDateFormat("EEE, MMM d", Locale.getDefault())
        while (true) {
            val now = Date()
            clockText = timeFmt.format(now)
            dateText = dateFmt.format(now)
            delay(15_000L)
        }
    }

    fun syncFromPlayer(player: Player) {
        val item: MediaItem? = player.currentMediaItem
        val meta = item?.mediaMetadata
        title = meta?.title?.toString()?.takeIf { it.isNotBlank() } ?: "Music Gallery"
        artist = meta?.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
        artworkUri = meta?.artworkUri
        currentTrackId = item?.mediaId?.toLongOrNull()
        isPlaying = player.isPlaying
        repeatMode = player.repeatMode
        durationMs = player.duration.coerceAtLeast(0L)
        if (!isScrubbing) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
        }
        if (player.mediaItemCount == 0 && player.playbackState == Player.STATE_IDLE) {
            onDismiss()
        }
    }

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var attachedListener: Player.Listener? = null

        future.addListener({
            val mc = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = mc
            syncFromPlayer(mc)
            val listener = object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = syncFromPlayer(mc)
                override fun onIsPlayingChanged(playing: Boolean) = syncFromPlayer(mc)
                override fun onRepeatModeChanged(mode: Int) = syncFromPlayer(mc)
                override fun onPlaybackStateChanged(playbackState: Int) = syncFromPlayer(mc)
            }
            attachedListener = listener
            mc.addListener(listener)
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            attachedListener?.let { l -> controller?.removeListener(l) }
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    LaunchedEffect(controller, isPlaying) {
        while (true) {
            val mc = controller
            if (mc != null && !isScrubbing) {
                positionMs = mc.currentPosition.coerceAtLeast(0L)
                durationMs = mc.duration.coerceAtLeast(0L)
            }
            delay(if (isPlaying) 500L else 1500L)
        }
    }

    LaunchedEffect(currentTrackId) {
        val id = currentTrackId
        isFavorite = if (id != null) {
            withContext(Dispatchers.IO) {
                val db = MusicGalleryDatabase(context.applicationContext)
                try {
                    id in db.getFavoriteIds()
                } finally {
                    db.close()
                }
            }
        } else false
    }

    LaunchedEffect(artworkUri) {
        val uri = artworkUri
        if (uri == null) {
            artworkBitmap = null
            palette = ArtworkPalette.Default
            return@LaunchedEffect
        }
        val bmp = withContext(Dispatchers.IO) {
            loadLockScreenArtwork(context, uri)
        }
        artworkBitmap = bmp
        palette = if (bmp != null) {
            withContext(Dispatchers.Default) {
                extractPaletteFromBitmap(bmp)
            }
        } else {
            ArtworkPalette.Default
        }
    }

    val artScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.93f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow),
        label = "lockScreenArtScale"
    )

    var verticalDragTotal by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050A14))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { verticalDragTotal = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        verticalDragTotal += dragAmount
                        if (verticalDragTotal < -140f) {
                            onDismiss()
                        }
                    },
                    onDragEnd = { verticalDragTotal = 0f }
                )
            }
    ) {
        LiquidAuraBackground(
            palette = palette,
            preset = glassShaderPreset,
            audioEnergy = audioEnergy
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Lock-screen clock header
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        letterSpacing = (-1.5).sp
                    ),
                    color = Color.White
                )
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }

            // Breathing Album Artwork
            Box(
                modifier = Modifier
                    .size(256.dp)
                    .graphicsLayer {
                        scaleX = artScale
                        scaleY = artScale
                    }
                    .clip(RoundedCornerShape(28.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(28.dp)),
                contentAlignment = Alignment.Center
            ) {
                val bmp = artworkBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Album artwork for $title",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(72.dp)
                    )
                }
            }

            // Track Info + Scrubber + Transport Controls
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(16.dp))

                val safeDuration = durationMs.coerceAtLeast(1L)
                val currentFraction = if (isScrubbing) scrubFraction else (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

                Slider(
                    value = currentFraction,
                    onValueChange = { frac ->
                        isScrubbing = true
                        scrubFraction = frac
                    },
                    onValueChangeFinished = {
                        val targetMs = (scrubFraction * safeDuration).toLong()
                        controller?.seekTo(targetMs)
                        positionMs = targetMs
                        isScrubbing = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = palette.accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = LockScreenPlayerActivity.formatLockScreenTime(
                            if (isScrubbing) (scrubFraction * safeDuration).toLong() else positionMs
                        ),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = LockScreenPlayerActivity.formatLockScreenTime(durationMs),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = Color.White.copy(alpha = 0.72f)
                    )
                }

                Spacer(Modifier.height(16.dp))

                // Main transport controls (all >= 48dp touch targets)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable { controller?.seekToPreviousMediaItem() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous track",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(palette.accent)
                            .clickable {
                                val mc = controller ?: return@clickable
                                if (mc.isPlaying) mc.pause() else mc.play()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = LiquidColors.contentOnAccent(palette.accent),
                            modifier = Modifier.size(38.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .clickable { controller?.seekToNextMediaItem() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next track",
                            tint = Color.White,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Secondary controls row: Favorite, Repeat, Open App
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                controller?.sendCustomCommand(
                                    SessionCommand(MusicPlaybackService.CMD_TOGGLE_FAVORITE, Bundle.EMPTY),
                                    Bundle.EMPTY
                                )
                                isFavorite = !isFavorite
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isFavorite) "Remove favorite" else "Favorite",
                            tint = if (isFavorite) Color(0xFFFF5C8A) else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable {
                                controller?.sendCustomCommand(
                                    SessionCommand(MusicPlaybackService.CMD_CYCLE_REPEAT, Bundle.EMPTY),
                                    Bundle.EMPTY
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Cycle repeat mode",
                            tint = if (repeatMode == Player.REPEAT_MODE_OFF) Color.White.copy(alpha = 0.65f) else palette.accent,
                            modifier = Modifier.size(24.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenFullApp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.OpenInNew,
                            contentDescription = "Open Music Gallery",
                            tint = Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }

            // Bottom dismiss / unlock hint
            LiquidGlassContainer(
                modifier = Modifier.clickable(onClick = onDismiss),
                shape = CircleShape,
                tint = Color.White.copy(alpha = 0.10f)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Swipe up to dismiss",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.8f)
                    )
                }
            }
        }
    }
}

private fun loadLockScreenArtwork(context: Context, uri: Uri): Bitmap? {
    return runCatching {
        val scheme = uri.scheme?.lowercase().orEmpty()
        if (scheme == "http" || scheme == "https") {
            if (!InputSanitizer.isSafePublicHttpsUrl(uri.toString(), allowHttpStream = true)) return null
            val conn = (URL(uri.toString()).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 6_000
            }
            try {
                conn.inputStream.use { BitmapFactory.decodeStream(it) }
            } finally {
                conn.disconnect()
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                runCatching { context.contentResolver.loadThumbnail(uri, Size(512, 512), null) }.getOrNull()
            } else {
                null
            } ?: context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
        }
    }.getOrNull()
}

private fun extractPaletteFromBitmap(bitmap: Bitmap): ArtworkPalette {
    val p = Palette.from(bitmap).generate()
    val primary = (p.vibrantSwatch?.rgb ?: p.lightVibrantSwatch?.rgb ?: p.dominantSwatch?.rgb)?.let { Color(it) }
        ?: ArtworkPalette.Default.primaryGlow
    val secondary = (p.darkVibrantSwatch?.rgb ?: p.mutedSwatch?.rgb ?: p.darkMutedSwatch?.rgb)?.let { Color(it) }
        ?: ArtworkPalette.Default.secondaryGlow
    val accent = (p.lightVibrantSwatch?.rgb ?: p.vibrantSwatch?.rgb)?.let { Color(it) }
        ?: ArtworkPalette.Default.accent
    return ArtworkPalette(primaryGlow = primary, secondaryGlow = secondary, accent = accent)
}
