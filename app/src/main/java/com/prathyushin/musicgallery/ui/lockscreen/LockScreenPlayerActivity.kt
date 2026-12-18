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
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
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

        fun formatRemainingTime(positionMs: Long, durationMs: Long): String {
            val remaining = (durationMs - positionMs).coerceAtLeast(0L)
            return "-${formatLockScreenTime(remaining)}"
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
        val dateFmt = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault())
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

    var aodMode by remember { mutableStateOf(false) }
    var aodShiftDp by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(aodMode) {
        if (aodMode) {
            var step = 0
            while (true) {
                aodShiftDp = when (step % 4) {
                    0 -> 0f
                    1 -> 6f
                    2 -> 0f
                    else -> -6f
                }
                step++
                delay(60_000L)
            }
        } else {
            aodShiftDp = 0f
        }
    }

    var verticalDragTotal by remember { mutableFloatStateOf(0f) }
    val safeDuration = durationMs.coerceAtLeast(1L)
    val displayPosMs = if (isScrubbing) (scrubFraction * safeDuration).toLong() else positionMs
    val currentFraction = if (isScrubbing) scrubFraction else (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (aodMode) Color.Black else Color(0xFF06080D))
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
        if (!aodMode) {
            // Soft atmospheric album aura behind Lock Screen
            LiquidAuraBackground(
                palette = palette,
                preset = glassShaderPreset,
                audioEnergy = audioEnergy
            )
            // Subtle dim scrim so the white lock-screen clock & glass card pop crisply
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to Color.Black.copy(alpha = 0.25f),
                                0.5f to Color.Black.copy(alpha = 0.35f),
                                1.0f to Color.Black.copy(alpha = 0.65f)
                            )
                        )
                    )
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp)
                .offset(y = aodShiftDp.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top bar: subtle mode switcher (Lock Screen <-> OLED AOD)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (aodMode) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.14f))
                        .border(0.75.dp, Color.White.copy(alpha = if (aodMode) 0.14f else 0.28f), CircleShape)
                        .clickable { aodMode = !aodMode }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = if (aodMode) Icons.Rounded.Lock else Icons.Rounded.DarkMode,
                        contentDescription = if (aodMode) "Switch to Lock Screen" else "Switch to Always-On Display",
                        tint = Color.White.copy(alpha = if (aodMode) 0.65f else 0.90f),
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = if (aodMode) "Lock View" else "AOD Mode",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White.copy(alpha = if (aodMode) 0.65f else 0.90f),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }

            // Lock Screen / AOD Clock Header
            Column(
                modifier = Modifier.padding(top = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = dateText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Medium
                    ),
                    color = Color.White.copy(alpha = if (aodMode) 0.56f else 0.84f)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = clockText,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = if (aodMode) 76.sp else 82.sp,
                        lineHeight = 86.sp,
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                        letterSpacing = (-2.0).sp
                    ),
                    color = Color.White.copy(alpha = if (aodMode) 0.72f else 0.96f)
                )
            }

            Spacer(Modifier.weight(1f))

            // Bottom Media Card: transitions smoothly between Frosted Liquid Glass Lock Screen Card & Pitch-Black AOD Pill
            AnimatedContent(
                targetState = aodMode,
                transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                label = "lockScreenAodSwitch"
            ) { isAod ->
                if (isAod) {
                    // Pitch-black OLED Always-On Display compact pill
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF0A0A0D))
                            .border(0.75.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(24.dp))
                            .clickable(onClick = onOpenFullApp)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color.White.copy(alpha = 0.06f)),
                            contentAlignment = Alignment.Center
                        ) {
                            val bmp = artworkBitmap
                            if (bmp != null) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize().graphicsLayer { alpha = 0.80f }
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.50f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "This phone",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                color = Color.White.copy(alpha = 0.45f),
                                maxLines = 1
                            )
                            Text(
                                text = title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = Color.White.copy(alpha = 0.80f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = artist,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.48f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .clickable { controller?.seekToPreviousMediaItem() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipPrevious,
                                    contentDescription = "Previous",
                                    tint = Color.White.copy(alpha = 0.62f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        val mc = controller ?: return@clickable
                                        if (mc.isPlaying) mc.pause() else mc.play()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White.copy(alpha = 0.82f),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .clickable { controller?.seekToNextMediaItem() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SkipNext,
                                    contentDescription = "Next",
                                    tint = Color.White.copy(alpha = 0.62f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                } else {
                    // Frosted Translucent Liquid Glass Lock Screen Media Card
                    val cardShape = RoundedCornerShape(30.dp)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .shadow(
                                elevation = 24.dp,
                                shape = cardShape,
                                ambientColor = Color.Black.copy(alpha = 0.45f),
                                spotColor = Color.Black.copy(alpha = 0.45f)
                            )
                            .clip(cardShape)
                            .background(Color.White.copy(alpha = 0.14f))
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.18f),
                                        Color.White.copy(alpha = 0.04f),
                                        Color.White.copy(alpha = 0.10f)
                                    )
                                )
                            )
                            .border(
                                width = 1.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.44f),
                                        Color.White.copy(alpha = 0.10f),
                                        Color.White.copy(alpha = 0.28f)
                                    )
                                ),
                                shape = cardShape
                            )
                            .padding(horizontal = 18.dp, vertical = 16.dp)
                    ) {
                        // Row 1: Artwork Thumbnail + Title/Artist + Mini EQ icon
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenFullApp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.Black.copy(alpha = 0.25f)),
                                contentAlignment = Alignment.Center
                            ) {
                                val bmp = artworkBitmap
                                if (bmp != null) {
                                    Image(
                                        bitmap = bmp.asImageBitmap(),
                                        contentDescription = title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = Color.White.copy(alpha = 0.72f),
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }

                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 18.sp
                                    ),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = artist,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Icon(
                                imageVector = Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = if (isPlaying) 0.85f else 0.38f),
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Spacer(Modifier.height(10.dp))

                        // Row 2: Elapsed | Slim Progress Bar | -Remaining
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = LockScreenPlayerActivity.formatLockScreenTime(displayPosMs),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White.copy(alpha = 0.72f)
                            )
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
                                    activeTrackColor = Color.White,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.24f)
                                ),
                                modifier = Modifier.weight(1f).height(22.dp)
                            )
                            Text(
                                text = LockScreenPlayerActivity.formatRemainingTime(displayPosMs, safeDuration),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.sp,
                                    fontFeatureSettings = "tnum"
                                ),
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }

                        Spacer(Modifier.height(6.dp))

                        // Row 3: Clean centered transport controls + Favorite + Output indicator
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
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
                                    contentDescription = "Favorite",
                                    tint = if (isFavorite) Color(0xFFFF5C8A) else Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(18.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { controller?.seekToPreviousMediaItem() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipPrevious,
                                        contentDescription = "Previous",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(54.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            val mc = controller ?: return@clickable
                                            if (mc.isPlaying) mc.pause() else mc.play()
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                        contentDescription = if (isPlaying) "Pause" else "Play",
                                        tint = Color.White,
                                        modifier = Modifier.size(42.dp)
                                    )
                                }

                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { controller?.seekToNextMediaItem() },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.SkipNext,
                                        contentDescription = "Next",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onOpenFullApp),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Headphones,
                                    contentDescription = "Audio output",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Subtle dismiss pill
            Row(
                modifier = Modifier
                    .clip(CircleShape)
                    .clickable(onClick = onDismiss)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (aodMode) 0.36f else 0.68f),
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = "Swipe up to dismiss",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = if (aodMode) 0.36f else 0.68f)
                )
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
