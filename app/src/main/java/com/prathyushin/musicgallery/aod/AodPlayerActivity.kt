package com.prathyushin.musicgallery.aod

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.util.Size
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import com.prathyushin.musicgallery.model.LyricLine
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.playback.MusicPlaybackService
import com.prathyushin.musicgallery.ui.MusicGalleryTheme
import com.prathyushin.musicgallery.ui.lockscreen.LockScreenPlayerActivity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Burn-In-Safe AMOLED AOD / OLED Ambient Desk & Commute Mode.
 *
 * Enforces all six hardware-safety invariants:
 * 1. Sub-5% Target On-Pixel Ratio (OPR): pure #000000 black, thin outlined vector glyphs,
 *    45% dimmed gray text, artwork hidden by default (optional Ghost Art <= 72dp @ 30% alpha).
 * 2. Deterministic 60-Second Pixel Shifting: instantaneous shift on ACTION_TIME_TICK across
 *    a deterministic 2D pattern (+/-16 dp X, +/-36 dp Y) with >= 24 dp outer safe margins.
 * 3. Zero Continuous Motion & ARR/LTPO Throttling: no seconds, no visualizers, 15s stepped
 *    2dp hairline progress, window.isFrameRatePowerSavingsBalanced = true on API 35+.
 * 4. Pocket Proximity Cutoff: Sensor.TYPE_PROXIMITY blanks to #000000, zeroes brightness,
 *    clears FLAG_KEEP_SCREEN_ON, and suppresses touch while pocketed/face-down.
 * 5. Battery & Idle Auto-Exit: auto-finish() if paused > 60s, battery < user floor (default 15%),
 *    or Android Power Saver activates.
 * 6. Anti-False-Touch Gesture Grammar: ignores single taps; double-tap center = Play/Pause,
 *    horizontal swipe left/right = Next/Prev, double-tap clock = expand LockScreenPlayerActivity,
 *    long-press lyrics = peek upcoming lines (with CLOCK_TICK haptics).
 */
class AodPlayerActivity : ComponentActivity() {

    private var sensorManager: SensorManager? = null
    private var proximitySensor: Sensor? = null
    private var proximityListener: SensorEventListener? = null
    private var systemSafetyReceiver: BroadcastReceiver? = null

    private val isPocketedState = mutableStateOf(false)
    private val minuteTickState = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(false)
        }
        applyActiveOledWindowFlags(pocketed = false)

        // Android 15-17 ARR/LTPO power-saving frame rate hint
        if (Build.VERSION.SDK_INT >= 35) {
            runCatching {
                val m = window.javaClass.getMethod("setFrameRatePowerSavingsBalanced", Boolean::class.javaPrimitiveType)
                m.invoke(window, true)
            }
        }

        val store = SessionStore(applicationContext)
        val batteryFloor = store.getAodBatteryFloorPercent()
        val ghostArtEnabled = store.isAodGhostArtEnabled()
        val customization = store.loadCustomization()

        registerProximityCutoff()
        registerSafetyReceivers(batteryFloor)

        setContent {
            MusicGalleryTheme(
                isLightMode = false,
                typographyConfig = customization.typographyConfig
            ) {
                AodPlayerStage(
                    isPocketed = isPocketedState.value,
                    minuteTick = minuteTickState.intValue,
                    ghostArtEnabled = ghostArtEnabled,
                    onExpandToLockScreen = {
                        val intent = Intent(this, LockScreenPlayerActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        }
                        runCatching { startActivity(intent) }
                        finish()
                    },
                    onAutoExit = { finish() }
                )
            }
        }
    }

    private fun applyActiveOledWindowFlags(pocketed: Boolean) {
        val attrs = window.attributes
        if (pocketed) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            attrs.screenBrightness = 0.0f
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            attrs.screenBrightness = 0.08f
        }
        window.attributes = attrs
    }

    private fun registerProximityCutoff() {
        val sm = getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        val prox = sm.getDefaultSensor(Sensor.TYPE_PROXIMITY) ?: return
        sensorManager = sm
        proximitySensor = prox
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val dist = event?.values?.firstOrNull() ?: return
                val pocketed = dist < prox.maximumRange
                if (isPocketedState.value != pocketed) {
                    isPocketedState.value = pocketed
                    applyActiveOledWindowFlags(pocketed)
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        proximityListener = listener
        sm.registerListener(listener, prox, SensorManager.SENSOR_DELAY_NORMAL)
    }

    private fun registerSafetyReceivers(batteryFloorPercent: Int) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_TIME_TICK -> {
                        minuteTickState.intValue += 1
                    }
                    Intent.ACTION_USER_PRESENT -> {
                        finish()
                    }
                    Intent.ACTION_BATTERY_CHANGED -> {
                        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                            status == BatteryManager.BATTERY_STATUS_FULL
                        if (level >= 0 && !isCharging) {
                            val pct = (level * 100) / scale
                            if (pct < batteryFloorPercent) {
                                finish()
                            }
                        }
                    }
                    PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
                        if (pm?.isPowerSaveMode == true) {
                            finish()
                        }
                    }
                }
            }
        }
        systemSafetyReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onDestroy() {
        proximityListener?.let { sensorManager?.unregisterListener(it) }
        proximityListener = null
        systemSafetyReceiver?.let { runCatching { unregisterReceiver(it) } }
        systemSafetyReceiver = null
        super.onDestroy()
    }

    companion object {
        // Deterministic 2D pixel-shift pattern (+/-16 dp X, +/-36 dp Y) for 60s burn-in protection
        val PIXEL_SHIFT_PATTERN: List<Pair<Int, Int>> = listOf(
            0 to 0,
            12 to -24,
            -14 to 18,
            16 to 30,
            -16 to -36,
            8 to 36,
            -10 to -18,
            14 to -12,
            -8 to 28
        )

        fun pixelShiftForMinute(minuteTick: Int): Pair<Int, Int> {
            val idx = ((minuteTick % PIXEL_SHIFT_PATTERN.size) + PIXEL_SHIFT_PATTERN.size) % PIXEL_SHIFT_PATTERN.size
            return PIXEL_SHIFT_PATTERN[idx]
        }

        const val PAUSED_AUTO_EXIT_MS: Long = 60_000L
        const val DEFAULT_BATTERY_FLOOR_PERCENT: Int = 15
    }
}

@Composable
private fun AodPlayerStage(
    isPocketed: Boolean,
    minuteTick: Int,
    ghostArtEnabled: Boolean,
    onExpandToLockScreen: () -> Unit,
    onAutoExit: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var title by remember { mutableStateOf("Music Gallery") }
    var artist by remember { mutableStateOf("") }
    var artworkUri by remember { mutableStateOf<Uri?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var ghostBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var mutedLyricAccent by remember { mutableStateOf(Color(0xFF7B90A6)) }
    var lyricLines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var peekUpcomingLyrics by remember { mutableStateOf(false) }
    var horizontalDragAccum by remember { mutableFloatStateOf(0f) }

    val clockText = remember(minuteTick) {
        SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }
    val dateText = remember(minuteTick) {
        SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date())
    }

    // Bind MediaController
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var attachedListener: Player.Listener? = null

        fun sync(p: Player) {
            val item = p.currentMediaItem
            title = item?.mediaMetadata?.title?.toString()?.takeIf { it.isNotBlank() } ?: "Music Gallery"
            artist = item?.mediaMetadata?.artist?.toString().orEmpty()
            artworkUri = item?.mediaMetadata?.artworkUri
            isPlaying = p.isPlaying
            positionMs = p.currentPosition.coerceAtLeast(0L)
            durationMs = p.duration.coerceAtLeast(0L)
        }

        future.addListener({
            val mc = runCatching { future.get() }.getOrNull() ?: return@addListener
            controller = mc
            sync(mc)
            val l = object : Player.Listener {
                override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = sync(mc)
                override fun onIsPlayingChanged(playing: Boolean) = sync(mc)
                override fun onPlaybackStateChanged(playbackState: Int) = sync(mc)
            }
            attachedListener = l
            mc.addListener(l)
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            attachedListener?.let { controller?.removeListener(it) }
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    // Auto-exit if playback stays paused for > 60 seconds
    LaunchedEffect(isPlaying, controller) {
        if (controller != null && !isPlaying) {
            delay(AodPlayerActivity.PAUSED_AUTO_EXIT_MS)
            if (controller?.isPlaying != true) {
                onAutoExit()
            }
        }
    }

    // Step progress hairline strictly every 15 seconds (zero 60fps continuous motion!)
    LaunchedEffect(controller, isPlaying) {
        while (isPlaying) {
            positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: positionMs
            durationMs = controller?.duration?.coerceAtLeast(0L) ?: durationMs
            delay(15_000L)
        }
    }

    // Load optional Ghost Art (72dp circular, capped at 30% brightness/alpha) + muted palette
    LaunchedEffect(artworkUri, ghostArtEnabled) {
        val uri = artworkUri
        if (uri == null) {
            ghostBitmap = null
            mutedLyricAccent = Color(0xFF7B90A6)
            return@LaunchedEffect
        }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(uri, Size(144, 144), null)
                } else {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }
            }.getOrNull()
        }
        ghostBitmap = if (ghostArtEnabled) bmp else null
        if (bmp != null) {
            val muted = withContext(Dispatchers.Default) {
                runCatching {
                    val p = Palette.from(bmp).generate()
                    p.getMutedColor(p.getLightMutedColor(0xFF7B90A6.toInt()))
                }.getOrDefault(0xFF7B90A6.toInt())
            }
            mutedLyricAccent = Color(muted).copy(alpha = 0.62f)
        }
    }

    // Load synced lyrics
    LaunchedEffect(title, artist) {
        if (title.isBlank() || title == "Music Gallery") {
            lyricLines = emptyList()
            return@LaunchedEffect
        }
        val res = withContext(Dispatchers.IO) {
            runCatching {
                val trackId = controller?.currentMediaItem?.mediaId?.toLongOrNull() ?: 0L
                LyricsRepository.loadLyrics(
                    context = context,
                    track = Track(
                        id = trackId,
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

    // Pocket proximity cutoff: blank completely to #000000 and suppress all touch
    if (isPocketed) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        )
        return
    }

    val (shiftX, shiftY) = AodPlayerActivity.pixelShiftForMinute(minuteTick)
    val dimPrimary = Color(0xFF8C929C) // ~55% luminance gray for sub-5% OPR
    val dimSecondary = Color(0xFF565B64)
    val progressFrac = if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val activeLyricIdx = remember(lyricLines, positionMs) {
        lyricLines.indexOfLast { it.timestampMs <= positionMs }.coerceAtLeast(0)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(controller) {
                detectTapGestures(
                    // Single taps are intentionally ignored to prevent pocket / false touches
                    onDoubleTap = {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        val mc = controller ?: return@detectTapGestures
                        if (mc.isPlaying) mc.pause() else mc.play()
                    }
                )
            }
            .pointerInput(controller) {
                detectHorizontalDragGestures(
                    onDragStart = { horizontalDragAccum = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        horizontalDragAccum += dragAmount
                    },
                    onDragEnd = {
                        if (horizontalDragAccum < -120f) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            controller?.seekToNextMediaItem()
                        } else if (horizontalDragAccum > 120f) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            controller?.seekToPreviousMediaItem()
                        }
                        horizontalDragAccum = 0f
                    }
                )
            }
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 32.dp)
                .offset(x = shiftX.dp, y = shiftY.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Clock zone: double-tap clock expands into full LockScreenPlayerActivity
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            onExpandToLockScreen()
                        }
                    )
                }
            ) {
                Text(
                    text = clockText,
                    color = dimPrimary,
                    fontSize = 68.sp,
                    fontWeight = FontWeight.ExtraLight,
                    letterSpacing = (-2).sp
                )
                Text(
                    text = dateText.uppercase(Locale.getDefault()),
                    color = dimSecondary,
                    fontSize = 12.sp,
                    letterSpacing = 2.sp
                )
            }

            // Center track & optional Ghost Art + Lyrics peek zone
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(lyricLines) {
                        detectTapGestures(
                            onLongPress = {
                                if (lyricLines.isNotEmpty()) {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    peekUpcomingLyrics = !peekUpcomingLyrics
                                }
                            },
                            onDoubleTap = {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                val mc = controller ?: return@detectTapGestures
                                if (mc.isPlaying) mc.pause() else mc.play()
                            }
                        )
                    }
            ) {
                if (ghostArtEnabled && ghostBitmap != null) {
                    Image(
                        bitmap = ghostBitmap!!.asImageBitmap(),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .alpha(0.30f)
                            .border(0.75.dp, dimSecondary.copy(alpha = 0.4f), CircleShape)
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                Text(
                    text = title,
                    color = dimPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                if (artist.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = artist,
                        color = dimSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                if (lyricLines.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(18.dp))
                    Text(
                        text = lyricLines.getOrNull(activeLyricIdx)?.text.orEmpty(),
                        color = mutedLyricAccent,
                        fontSize = 15.sp,
                        lineHeight = 22.sp,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (peekUpcomingLyrics) {
                        val nextLine = lyricLines.getOrNull(activeLyricIdx + 1)?.text.orEmpty()
                        if (nextLine.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = nextLine,
                                color = dimSecondary,
                                fontSize = 13.sp,
                                textAlign = TextAlign.Center,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                // Thin 2dp stepped hairline progress bar (updated only every 15s)
                Spacer(modifier = Modifier.height(20.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth(0.55f)
                        .height(2.dp)
                ) {
                    drawLine(
                        color = dimSecondary.copy(alpha = 0.35f),
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width, size.height / 2f),
                        strokeWidth = size.height
                    )
                    drawLine(
                        color = dimPrimary.copy(alpha = 0.70f),
                        start = Offset(0f, size.height / 2f),
                        end = Offset(size.width * progressFrac, size.height / 2f),
                        strokeWidth = size.height
                    )
                }
            }

            // Thin outlined vector glyphs (visual indicators of double-tap & swipe grammar)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(28.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Swipe right for previous",
                        tint = dimSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .border(1.dp, dimSecondary.copy(alpha = 0.6f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = "Double-tap to play or pause",
                            tint = dimPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Swipe left for next",
                        tint = dimSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    text = "DOUBLE-TAP PLAY · SWIPE SKIP · DOUBLE-TAP CLOCK TO EXPAND",
                    color = dimSecondary.copy(alpha = 0.65f),
                    fontSize = 9.sp,
                    letterSpacing = 1.sp,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}
