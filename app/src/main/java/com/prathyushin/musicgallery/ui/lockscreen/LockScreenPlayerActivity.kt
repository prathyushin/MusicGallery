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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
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
import com.prathyushin.musicgallery.aod.AodPlayerActivity
import com.prathyushin.musicgallery.data.GlassShaderPreset
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.data.MusicGalleryDatabase
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.model.LyricLine
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.playback.MusicPlaybackService
import com.prathyushin.musicgallery.playback.PlaybackTelemetryBus
import com.prathyushin.musicgallery.playback.clampSeekTarget
import com.prathyushin.musicgallery.playback.shouldRestartOnPrevious
import com.prathyushin.musicgallery.ui.MusicGalleryTheme
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.LiquidAuraBackground
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Isolated Full-Screen Liquid Glass Lock Screen Player (showWhenLocked="true").
 *
 * Features a 3-page horizontal swipe layout inspired by iOS 26/27 & Musicolet:
 * - Page 0 (Swipe Left): Interactive synced lyrics with live +/-0.5s sync offset controls.
 * - Page 1 (Center): Full-bleed Liquid Glass artwork, clock, floating glass transport dock,
 *   user-tunable Glass Tint slider, and one-tap switch to burn-in-safe OLED Ambient AOD.
 * - Page 2 (Swipe Right): Live playback queue for instant track jumps without unlocking.
 *
 * Enforces strict keyguard isolation: any navigation leaving the playback sandbox invokes
 * KeyguardManager.requestDismissKeyguard() before starting MainActivity, and ACTION_USER_PRESENT
 * finishes immediately upon unlock.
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

        val store = SessionStore(applicationContext)
        val customization = store.loadCustomization()

        setContent {
            MusicGalleryTheme(
                isLightMode = false,
                typographyConfig = customization.typographyConfig
            ) {
                LockScreenPlayerStage(
                    glassShaderPreset = customization.glassShaderPreset,
                    initialGlassTint = store.getLockScreenGlassTint(),
                    onGlassTintChanged = { store.setLockScreenGlassTint(it) },
                    onDismiss = { finishWithoutAnimation() },
                    onLaunchOledAod = {
                        val aodIntent = Intent(this, AodPlayerActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        runCatching { startActivity(aodIntent) }
                        finishWithoutAnimation()
                    },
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

private data class LockQueueRow(
    val index: Int,
    val title: String,
    val artist: String
)

@Composable
private fun LockScreenPlayerStage(
    glassShaderPreset: GlassShaderPreset,
    initialGlassTint: Float,
    onGlassTintChanged: (Float) -> Unit,
    onDismiss: () -> Unit,
    onLaunchOledAod: () -> Unit,
    onOpenFullApp: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val audioEnergy by PlaybackTelemetryBus.livePeakAmplitude.collectAsState()

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var title by remember { mutableStateOf("Music Gallery") }
    var artist by remember { mutableStateOf("Ready to play") }
    var artworkUri by remember { mutableStateOf<Uri?>(null) }
    var currentTrackId by remember { mutableStateOf<Long?>(null) }
    var currentIndex by remember { mutableIntStateOf(0) }
    var queueRows by remember { mutableStateOf<List<LockQueueRow>>(emptyList()) }
    var isPlaying by remember { mutableStateOf(false) }
    var repeatMode by remember { mutableIntStateOf(Player.REPEAT_MODE_OFF) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var isFavorite by remember { mutableStateOf(false) }
    var artworkBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var palette by remember { mutableStateOf(ArtworkPalette.Default) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubFraction by remember { mutableFloatStateOf(0f) }

    var glassTint by remember { mutableFloatStateOf(initialGlassTint) }
    var showTintSlider by remember { mutableStateOf(false) }
    var lyricLines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var lyricOffsetMs by remember { mutableLongStateOf(0L) }

    var clockText by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    var dateText by remember { mutableStateOf(SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date())) }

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
        currentIndex = player.currentMediaItemIndex.coerceAtLeast(0)
        isPlaying = player.isPlaying
        repeatMode = player.repeatMode
        durationMs = player.duration.coerceAtLeast(0L)
        if (!isScrubbing) {
            positionMs = player.currentPosition.coerceAtLeast(0L)
        }
        val count = player.mediaItemCount.coerceAtMost(80)
        queueRows = (0 until count).map { idx ->
            val qMeta = player.getMediaItemAt(idx).mediaMetadata
            LockQueueRow(
                index = idx,
                title = qMeta.title?.toString()?.takeIf { it.isNotBlank() } ?: "Track ${idx + 1}",
                artist = qMeta.artist?.toString()?.takeIf { it.isNotBlank() } ?: "Unknown Artist"
            )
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
        val bmp = withContext(Dispatchers.IO) { loadLockScreenArtwork(context, uri) }
        artworkBitmap = bmp
        palette = if (bmp != null) {
            withContext(Dispatchers.Default) { extractPaletteFromBitmap(bmp) }
        } else ArtworkPalette.Default
    }

    LaunchedEffect(currentTrackId, title, artist) {
        lyricOffsetMs = 0L
        if (title.isBlank() || title == "Music Gallery") {
            lyricLines = emptyList()
            return@LaunchedEffect
        }
        val res = withContext(Dispatchers.IO) {
            runCatching {
                LyricsRepository.loadLyrics(
                    context = context,
                    track = Track(
                        id = currentTrackId ?: 0L,
                        title = title,
                        artist = artist,
                        album = "",
                        durationMs = durationMs
                    ),
                    allowOnline = false
                )
            }.getOrNull()
        }
        lyricLines = res?.lines.orEmpty()
    }

    val pagerState = rememberPagerState(initialPage = 1, pageCount = { 3 })
    var verticalDragTotal by remember { mutableFloatStateOf(0f) }
    val safeDuration = durationMs.coerceAtLeast(1L)
    val displayPosMs = if (isScrubbing) (scrubFraction * safeDuration).toLong() else positionMs
    val currentFraction = if (isScrubbing) scrubFraction else (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF06080D))
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { verticalDragTotal = 0f },
                    onVerticalDrag = { _, dragAmount ->
                        verticalDragTotal += dragAmount
                        if (verticalDragTotal < -160f) onDismiss()
                    },
                    onDragEnd = { verticalDragTotal = 0f }
                )
            }
    ) {
        // Full-bleed Liquid Glass ambient aura
        LiquidAuraBackground(
            palette = palette,
            preset = glassShaderPreset,
            audioEnergy = audioEnergy
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to Color.Black.copy(alpha = (0.18f + glassTint * 0.25f).coerceIn(0.15f, 0.72f)),
                            0.55f to Color.Black.copy(alpha = (0.26f + glassTint * 0.30f).coerceIn(0.20f, 0.78f)),
                            1.0f to Color.Black.copy(alpha = (0.52f + glassTint * 0.34f).coerceIn(0.45f, 0.90f))
                        )
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar: 3-page switcher pills (Lyrics | Player | Queue) + Tint & OLED Ambient
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.10f))
                        .border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val tabs = listOf(
                        Triple(0, "Lyrics", Icons.Rounded.Lyrics),
                        Triple(1, "Now", Icons.Rounded.MusicNote),
                        Triple(2, "Queue", Icons.Rounded.QueueMusic)
                    )
                    tabs.forEach { (idx, label, icon) ->
                        val active = pagerState.currentPage == idx
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) Color.White.copy(alpha = 0.22f) else Color.Transparent)
                                .clickable { scope.launch { pagerState.animateScrollToPage(idx) } }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(14.dp))
                            if (active) {
                                Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = if (showTintSlider) 0.24f else 0.12f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                            .clickable { showTintSlider = !showTintSlider },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = "Glass Tint", tint = Color.White, modifier = Modifier.size(17.dp))
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                            .clickable(onClick = onLaunchOledAod)
                            .padding(horizontal = 11.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(Icons.Rounded.DarkMode, contentDescription = "OLED Ambient", tint = Color.White, modifier = Modifier.size(15.dp))
                        Text("OLED", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            if (showTintSlider) {
                Spacer(modifier = Modifier.height(8.dp))
                LiquidGlassContainer(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Glass Tint", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        Slider(
                            value = glassTint,
                            onValueChange = {
                                glassTint = it
                                onGlassTintChanged(it)
                            },
                            valueRange = 0.15f..0.92f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // 3-Page Horizontal Swipe Stage: Left = Lyrics, Center = Art/Transport, Right = Queue
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                when (page) {
                    0 -> LockScreenLyricsPage(
                        lines = lyricLines,
                        positionMs = positionMs + lyricOffsetMs,
                        offsetMs = lyricOffsetMs,
                        accent = palette.accent,
                        onAdjustOffset = { delta -> lyricOffsetMs += delta },
                        onResetOffset = { lyricOffsetMs = 0L },
                        onSeekToLine = { ts -> controller?.seekTo(clampSeekTarget(ts, safeDuration)) }
                    )
                    1 -> LockScreenCenterArtPage(
                        clockText = clockText,
                        dateText = dateText,
                        title = title,
                        artist = artist,
                        artworkBitmap = artworkBitmap,
                        isPlaying = isPlaying,
                        isFavorite = isFavorite,
                        repeatMode = repeatMode,
                        displayPosMs = displayPosMs,
                        safeDuration = safeDuration,
                        currentFraction = currentFraction,
                        accent = palette.accent,
                        onScrubChange = { frac ->
                            isScrubbing = true
                            scrubFraction = frac
                        },
                        onScrubFinish = {
                            isScrubbing = false
                            controller?.seekTo(
                                clampSeekTarget((scrubFraction * safeDuration).toLong(), safeDuration)
                            )
                        },
                        onPrev = {
                            val mc = controller ?: return@LockScreenCenterArtPage
                            if (shouldRestartOnPrevious(mc.currentPosition, mc.hasPreviousMediaItem())) {
                                mc.seekTo(0L)
                            } else {
                                mc.seekToPreviousMediaItem()
                            }
                        },
                        onPlayPause = {
                            val mc = controller ?: return@LockScreenCenterArtPage
                            if (mc.isPlaying) mc.pause() else mc.play()
                        },
                        onNext = {
                            val mc = controller ?: return@LockScreenCenterArtPage
                            if (mc.hasNextMediaItem()) {
                                mc.seekToNextMediaItem()
                            } else if (mc.repeatMode == Player.REPEAT_MODE_ALL && mc.mediaItemCount > 0) {
                                mc.seekTo(0, 0L)
                            }
                        },
                        onToggleFavorite = {
                            controller?.sendCustomCommand(
                                SessionCommand(MusicPlaybackService.CMD_TOGGLE_FAVORITE, Bundle.EMPTY),
                                Bundle.EMPTY
                            )
                            isFavorite = !isFavorite
                        },
                        onCycleRepeat = {
                            controller?.sendCustomCommand(
                                SessionCommand(MusicPlaybackService.CMD_CYCLE_REPEAT, Bundle.EMPTY),
                                Bundle.EMPTY
                            )
                        },
                        onOpenFullApp = onOpenFullApp
                    )
                    2 -> LockScreenQueuePage(
                        rows = queueRows,
                        currentIndex = currentIndex,
                        accent = palette.accent,
                        onSelectTrack = { idx ->
                            controller?.seekToDefaultPosition(idx)
                            controller?.play()
                        }
                    )
                }
            }

            // Subtle swipe-up dismiss cue
            Row(
                modifier = Modifier
                    .padding(top = 6.dp)
                    .clickable(onClick = onDismiss),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Dismiss", tint = Color.White.copy(alpha = 0.55f), modifier = Modifier.size(16.dp))
                Text(
                    text = "SWIPE UP TO RETURN",
                    color = Color.White.copy(alpha = 0.50f),
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp
                )
            }
        }
    }
}

@Composable
private fun LockScreenCenterArtPage(
    clockText: String,
    dateText: String,
    title: String,
    artist: String,
    artworkBitmap: Bitmap?,
    isPlaying: Boolean,
    isFavorite: Boolean,
    repeatMode: Int,
    displayPosMs: Long,
    safeDuration: Long,
    currentFraction: Float,
    accent: Color,
    onScrubChange: (Float) -> Unit,
    onScrubFinish: () -> Unit,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenFullApp: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = clockText,
                color = Color.White,
                fontSize = 62.sp,
                fontWeight = FontWeight.Light,
                letterSpacing = (-2).sp
            )
            Text(
                text = dateText,
                color = Color.White.copy(alpha = 0.72f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
        }

        // Full-bleed rounded album art card
        Box(
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .aspectRatio(1f)
                .shadow(28.dp, RoundedCornerShape(28.dp))
                .clip(RoundedCornerShape(28.dp))
                .background(Color.White.copy(alpha = 0.08f))
                .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(28.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (artworkBitmap != null) {
                Image(
                    bitmap = artworkBitmap.asImageBitmap(),
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.45f),
                    modifier = Modifier.size(64.dp)
                )
            }
        }

        // Floating Liquid Glass transport dock
        LiquidGlassContainer(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = artist,
                            color = Color.White.copy(alpha = 0.70f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable(onClick = onOpenFullApp),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = "Open full app", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                }

                Slider(
                    value = currentFraction,
                    onValueChange = onScrubChange,
                    onValueChangeFinished = onScrubFinish,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.22f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = LockScreenPlayerActivity.formatLockScreenTime(displayPosMs),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.sp
                    )
                    Text(
                        text = LockScreenPlayerActivity.formatRemainingTime(displayPosMs, safeDuration),
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.sp
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onCycleRepeat),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = "Repeat",
                            tint = if (repeatMode == Player.REPEAT_MODE_OFF) Color.White.copy(alpha = 0.55f) else accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onPrev),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Box(
                        modifier = Modifier
                            .size(58.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(onClick = onPlayPause),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = Color(0xFF0A0D14),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    Box(
                        modifier = Modifier.size(48.dp).clip(CircleShape).clickable(onClick = onNext),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Box(
                        modifier = Modifier.size(44.dp).clip(CircleShape).clickable(onClick = onToggleFavorite),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) Color(0xFFFF4D6D) else Color.White.copy(alpha = 0.65f),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LockScreenLyricsPage(
    lines: List<LyricLine>,
    positionMs: Long,
    offsetMs: Long,
    accent: Color,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onSeekToLine: (Long) -> Unit
) {
    val activeIdx = remember(lines, positionMs) {
        lines.indexOfLast { it.timestampMs <= positionMs }.coerceAtLeast(0)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(activeIdx) {
        if (lines.isNotEmpty() && activeIdx in lines.indices) {
            runCatching { listState.animateScrollToItem((activeIdx - 2).coerceAtLeast(0)) }
        }
    }

    LiquidGlassContainer(modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(28.dp)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Synced Lyrics", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    SyncOffsetPill("-0.5s") { onAdjustOffset(-500L) }
                    SyncOffsetPill(
                        if (offsetMs == 0L) "Sync" else String.format(Locale.US, "%+.1fs", offsetMs / 1000f)
                    ) { onResetOffset() }
                    SyncOffsetPill("+0.5s") { onAdjustOffset(500L) }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            if (lines.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No offline .lrc lyrics cached for this track yet.",
                        color = Color.White.copy(alpha = 0.62f),
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    itemsIndexed(lines) { index, line ->
                        val isActive = index == activeIdx
                        Text(
                            text = line.text,
                            color = if (isActive) accent else Color.White.copy(alpha = 0.55f),
                            fontSize = if (isActive) 22.sp else 16.sp,
                            lineHeight = if (isActive) 30.sp else 24.sp,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSeekToLine(line.timestampMs) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SyncOffsetPill(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp)
    ) {
        Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun LockScreenQueuePage(
    rows: List<LockQueueRow>,
    currentIndex: Int,
    accent: Color,
    onSelectTrack: (Int) -> Unit
) {
    LiquidGlassContainer(modifier = Modifier.fillMaxSize(), shape = RoundedCornerShape(28.dp)) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(18.dp)
        ) {
            Text("Up Next Queue", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(
                text = "${rows.size} tracks · Tap any song to jump immediately",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 12.sp
            )
            Spacer(modifier = Modifier.height(12.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                itemsIndexed(rows) { _, row ->
                    val active = row.index == currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (active) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.06f))
                            .border(
                                width = 0.75.dp,
                                color = if (active) accent.copy(alpha = 0.7f) else Color.White.copy(alpha = 0.10f),
                                shape = RoundedCornerShape(16.dp)
                            )
                            .clickable { onSelectTrack(row.index) }
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${row.index + 1}",
                            color = if (active) accent else Color.White.copy(alpha = 0.5f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(26.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = row.title,
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = row.artist,
                                color = Color.White.copy(alpha = 0.62f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun loadLockScreenArtwork(context: Context, uri: Uri): Bitmap? {
    val scheme = uri.scheme?.lowercase().orEmpty()
    return runCatching {
        if (scheme == "http" || scheme == "https") {
            if (!InputSanitizer.isSafePublicHttpsUrl(uri.toString(), allowHttpStream = true)) return null
            val conn = (URL(uri.toString()).openConnection() as HttpURLConnection).apply {
                connectTimeout = 6_000
                readTimeout = 6_000
            }
            conn.inputStream.use { BitmapFactory.decodeStream(it) }.also { conn.disconnect() }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.loadThumbnail(uri, Size(512, 512), null)
            } else {
                context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
            }
        }
    }.getOrNull()
}

private fun extractPaletteFromBitmap(bitmap: Bitmap): ArtworkPalette {
    val p = Palette.from(bitmap).generate()
    val dominant = Color(p.getDominantColor(0xFF0A1424.toInt()))
    val vibrant = Color(p.getVibrantColor(p.getLightVibrantColor(0xFF3781FC.toInt())))
    val muted = Color(p.getDarkMutedColor(0xFF06080D.toInt()))
    return ArtworkPalette(
        primaryGlow = dominant,
        secondaryGlow = muted,
        accent = vibrant
    )
}
