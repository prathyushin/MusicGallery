package com.prathyushin.musicgallery.aod

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.os.Build
import android.util.Size
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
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
import androidx.media3.session.SessionToken
import androidx.palette.graphics.Palette
import com.prathyushin.musicgallery.MainActivity
import com.prathyushin.musicgallery.model.LyricLine
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.data.LyricsRepository
import com.prathyushin.musicgallery.data.SessionStore
import com.prathyushin.musicgallery.playback.AmbientSoundscapeEngine
import com.prathyushin.musicgallery.playback.AmbientSoundMode
import com.prathyushin.musicgallery.playback.MusicPlaybackService
import com.prathyushin.musicgallery.ui.MusicGalleryTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Android DreamService / StandBy OLED Charging Screen Saver.
 *
 * - Landscape Docked Mode: Apple Music iOS 27 side-by-side console on pure #000000
 *   (left 42%: dimmed vinyl/rounded art, clock, outlined transport controls;
 *   right 58%: large synced lyrics from LyricsRepository tinted in ArtworkPalette).
 * - Portrait Nightstand Mode: automatic low-lux (< 5 lux) red-monochrome shift via
 *   Sensor.TYPE_LIGHT paired with 60-second anti-burn-in pixel drift.
 * - Idle Mode: minimal StandBy clock with one-tap triggers for "Surprise Me" radio
 *   and AmbientSoundscapeEngine sleep mixes (Monsoon Rain, Warm Fireplace).
 */
class MusicStandByDreamService : DreamServiceCompat() {

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        val store = SessionStore(applicationContext)
        isInteractive = true
        isFullscreen = true
        isScreenBright = store.isStandByKeepBrightEnabled()

        val customization = store.loadCustomization()
        setComposeContent {
            MusicGalleryTheme(
                isLightMode = false,
                typographyConfig = customization.typographyConfig
            ) {
                StandByDreamContent(
                    redNightstandEnabled = store.isStandByRedNightstandEnabled(),
                    onOpenSurpriseMe = {
                        val intent = Intent(applicationContext, MainActivity::class.java).apply {
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                            data = Uri.parse("musicgallery://action/surprise_me")
                        }
                        runCatching { startActivity(intent) }
                        finish()
                    }
                )
            }
        }
    }

    companion object {
        internal val BURN_IN_DRIFT_STEPS: List<Pair<Int, Int>> = listOf(
            0 to 0,
            8 to -10,
            -8 to 10,
            10 to 8,
            -10 to -8,
            0 to 12,
            0 to -12
        )

        fun driftOffsetForStep(step: Int): Pair<Int, Int> {
            val idx = ((step % BURN_IN_DRIFT_STEPS.size) + BURN_IN_DRIFT_STEPS.size) % BURN_IN_DRIFT_STEPS.size
            return BURN_IN_DRIFT_STEPS[idx]
        }
    }
}

@Composable
private fun StandByDreamContent(
    redNightstandEnabled: Boolean,
    onOpenSurpriseMe: () -> Unit
) {
    val context = LocalContext.current
    val config = LocalConfiguration.current
    val isLandscape = config.orientation == Configuration.ORIENTATION_LANDSCAPE

    var controller by remember { mutableStateOf<MediaController?>(null) }
    var title by remember { mutableStateOf("") }
    var artist by remember { mutableStateOf("") }
    var artworkUri by remember { mutableStateOf<Uri?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var hasMedia by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var artworkBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var accentColor by remember { mutableStateOf(Color(0xFF64DBE8)) }
    var lyricLines by remember { mutableStateOf<List<LyricLine>>(emptyList()) }
    var activeAmbient by remember { mutableStateOf(AmbientSoundMode.OFF) }

    var clockText by remember { mutableStateOf(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())) }
    var dateText by remember { mutableStateOf(SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date())) }
    var driftStep by remember { mutableIntStateOf(0) }
    var isLowLux by remember { mutableStateOf(false) }

    // Minute-boundary clock + deterministic anti-burn-in drift
    DisposableEffect(context) {
        val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                val now = Date()
                clockText = SimpleDateFormat("HH:mm", Locale.getDefault()).format(now)
                dateText = SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(now)
                driftStep += 1
            }
        }
        val filter = IntentFilter(Intent.ACTION_TIME_TICK)
        ContextCompat.registerReceiver(context, timeReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        onDispose { runCatching { context.unregisterReceiver(timeReceiver) } }
    }

    // Low-lux ambient light sensor for automatic red-monochrome nightstand mode
    DisposableEffect(context, redNightstandEnabled) {
        if (!redNightstandEnabled) {
            isLowLux = false
            return@DisposableEffect onDispose {}
        }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val lightSensor = sm?.getDefaultSensor(Sensor.TYPE_LIGHT)
        if (sm == null || lightSensor == null) {
            return@DisposableEffect onDispose {}
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent?) {
                val lux = event?.values?.firstOrNull() ?: return
                isLowLux = lux < 5.0f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sm.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { sm.unregisterListener(listener) }
    }

    // Bind MediaController to MusicPlaybackService
    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, MusicPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var listener: Player.Listener? = null

        fun sync(p: Player) {
            val item = p.currentMediaItem
            hasMedia = item != null && p.mediaItemCount > 0
            title = item?.mediaMetadata?.title?.toString().orEmpty()
            artist = item?.mediaMetadata?.artist?.toString().orEmpty()
            artworkUri = item?.mediaMetadata?.artworkUri
            isPlaying = p.isPlaying
            positionMs = p.currentPosition.coerceAtLeast(0L)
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
            listener = l
            mc.addListener(l)
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            listener?.let { controller?.removeListener(it) }
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    // Load artwork + vibrant palette tint
    LaunchedEffect(artworkUri) {
        val uri = artworkUri
        if (uri == null) {
            artworkBitmap = null
            accentColor = Color(0xFF64DBE8)
            return@LaunchedEffect
        }
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(uri, Size(256, 256), null)
                } else {
                    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                }
            }.getOrNull()
        }
        artworkBitmap = bmp
        if (bmp != null) {
            val vibrant = withContext(Dispatchers.Default) {
                runCatching {
                    val p = Palette.from(bmp).generate()
                    p.getLightVibrantColor(p.getVibrantColor(0xFF64DBE8.toInt()))
                }.getOrDefault(0xFF64DBE8.toInt())
            }
            accentColor = Color(vibrant)
        }
    }

    // Load synced lyrics for the active track
    LaunchedEffect(title, artist) {
        if (title.isBlank()) {
            lyricLines = emptyList()
            return@LaunchedEffect
        }
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val trackId = controller?.currentMediaItem?.mediaId?.toLongOrNull() ?: 0L
                LyricsRepository.loadLyrics(
                    context = context,
                    track = Track(
                        id = trackId,
                        title = title,
                        artist = artist,
                        album = "",
                        durationMs = controller?.duration?.coerceAtLeast(0L) ?: 0L
                    ),
                    allowOnline = false
                )
            }.getOrNull()
        }
        lyricLines = result?.lines.orEmpty()
    }

    // Step position only on lyric boundaries (1s cadence while playing)
    LaunchedEffect(controller, isPlaying, lyricLines) {
        while (isPlaying && lyricLines.isNotEmpty()) {
            positionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: positionMs
            delay(900L)
        }
    }

    val nightRedMode = !isLandscape && redNightstandEnabled && isLowLux
    val primaryTint = if (nightRedMode) Color(0xFFB7332A) else Color.White.copy(alpha = 0.78f)
    val secondaryTint = if (nightRedMode) Color(0xFF7A221D) else Color.White.copy(alpha = 0.44f)
    val activeLyricTint = if (nightRedMode) Color(0xFFD63E34) else accentColor.copy(alpha = 0.90f)
    val (driftX, driftY) = MusicStandByDreamService.driftOffsetForStep(driftStep)

    val activeLyricIndex = remember(lyricLines, positionMs) {
        lyricLines.indexOfLast { it.timestampMs <= positionMs }.coerceAtLeast(0)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .padding(28.dp)
            .offset(x = driftX.dp, y = driftY.dp)
    ) {
        if (!hasMedia) {
            // Idle StandBy Clock + one-tap Surprise Me & Ambient Soundscapes
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = clockText,
                    color = primaryTint,
                    fontSize = 84.sp,
                    fontWeight = FontWeight.Light,
                    letterSpacing = (-2).sp
                )
                Text(
                    text = dateText.uppercase(Locale.getDefault()),
                    color = secondaryTint,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 2.sp
                )
                Spacer(modifier = Modifier.height(28.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StandByQuickPill(
                        label = "Surprise Me",
                        icon = Icons.Rounded.Shuffle,
                        tint = primaryTint,
                        active = false,
                        onClick = onOpenSurpriseMe
                    )
                    StandByQuickPill(
                        label = "Monsoon Rain",
                        icon = Icons.Rounded.WaterDrop,
                        tint = primaryTint,
                        active = activeAmbient == AmbientSoundMode.MONSOON_RAIN,
                        onClick = {
                            if (activeAmbient == AmbientSoundMode.MONSOON_RAIN) {
                                AmbientSoundscapeEngine.stop()
                                activeAmbient = AmbientSoundMode.OFF
                            } else {
                                AmbientSoundscapeEngine.setMode(AmbientSoundMode.MONSOON_RAIN)
                                activeAmbient = AmbientSoundMode.MONSOON_RAIN
                            }
                        }
                    )
                    StandByQuickPill(
                        label = "Fireplace",
                        icon = Icons.Rounded.LocalFireDepartment,
                        tint = primaryTint,
                        active = activeAmbient == AmbientSoundMode.FIREPLACE,
                        onClick = {
                            if (activeAmbient == AmbientSoundMode.FIREPLACE) {
                                AmbientSoundscapeEngine.stop()
                                activeAmbient = AmbientSoundMode.OFF
                            } else {
                                AmbientSoundscapeEngine.setMode(AmbientSoundMode.FIREPLACE)
                                activeAmbient = AmbientSoundMode.FIREPLACE
                            }
                        }
                    )
                }
            }
        } else if (isLandscape) {
            // Landscape Docked Mode: Left 42% vinyl/art + clock + outlined controls | Right 58% synced lyrics
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(0.42f)
                        .fillMaxHeight(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = clockText,
                        color = primaryTint,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Light
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Box(
                        modifier = Modifier
                            .size(136.dp)
                            .clip(CircleShape)
                            .border(1.dp, primaryTint.copy(alpha = 0.25f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (artworkBitmap != null) {
                            Image(
                                bitmap = artworkBitmap!!.asImageBitmap(),
                                contentDescription = title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .alpha(0.65f)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = null,
                                tint = secondaryTint,
                                modifier = Modifier.size(44.dp)
                            )
                        }
                        // Subtle vinyl spindle hole
                        Canvas(modifier = Modifier.size(22.dp)) {
                            drawCircle(color = Color.Black)
                            drawCircle(color = primaryTint.copy(alpha = 0.3f), style = Stroke(width = 1.5f))
                        }
                    }
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = title,
                        color = primaryTint,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = artist,
                        color = secondaryTint,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    StandByTransportRow(
                        isPlaying = isPlaying,
                        tint = primaryTint,
                        onPrev = { controller?.seekToPreviousMediaItem() },
                        onPlayPause = {
                            val mc = controller ?: return@StandByTransportRow
                            if (mc.isPlaying) mc.pause() else mc.play()
                        },
                        onNext = { controller?.seekToNextMediaItem() }
                    )
                }

                Spacer(modifier = Modifier.width(24.dp))

                Column(
                    modifier = Modifier
                        .weight(0.58f)
                        .fillMaxHeight()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.Start
                ) {
                    if (lyricLines.isNotEmpty()) {
                        val currentLine = lyricLines.getOrNull(activeLyricIndex)?.text.orEmpty()
                        val nextLine = lyricLines.getOrNull(activeLyricIndex + 1)?.text.orEmpty()
                        val thirdLine = lyricLines.getOrNull(activeLyricIndex + 2)?.text.orEmpty()
                        Text(
                            text = currentLine,
                            color = activeLyricTint,
                            fontSize = 30.sp,
                            lineHeight = 38.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (nextLine.isNotBlank()) {
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = nextLine,
                                color = secondaryTint,
                                fontSize = 20.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (thirdLine.isNotBlank()) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = thirdLine,
                                color = secondaryTint.copy(alpha = 0.55f),
                                fontSize = 17.sp,
                                lineHeight = 24.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Text(
                            text = title,
                            color = activeLyricTint,
                            fontSize = 32.sp,
                            lineHeight = 40.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = artist,
                            color = secondaryTint,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        } else {
            // Portrait Nightstand Mode (with automatic low-lux red-monochrome shift)
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = clockText,
                        color = primaryTint,
                        fontSize = 72.sp,
                        fontWeight = FontWeight.Light,
                        letterSpacing = (-2).sp
                    )
                    Text(
                        text = dateText.uppercase(Locale.getDefault()),
                        color = secondaryTint,
                        fontSize = 12.sp,
                        letterSpacing = 2.sp
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (lyricLines.isNotEmpty()) {
                        Text(
                            text = lyricLines.getOrNull(activeLyricIndex)?.text.orEmpty(),
                            color = activeLyricTint,
                            fontSize = 22.sp,
                            lineHeight = 30.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                    }
                    Text(
                        text = title,
                        color = primaryTint,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = artist,
                        color = secondaryTint,
                        fontSize = 14.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center
                    )
                }

                StandByTransportRow(
                    isPlaying = isPlaying,
                    tint = primaryTint,
                    onPrev = { controller?.seekToPreviousMediaItem() },
                    onPlayPause = {
                        val mc = controller ?: return@StandByTransportRow
                        if (mc.isPlaying) mc.pause() else mc.play()
                    },
                    onNext = { controller?.seekToNextMediaItem() }
                )
            }
        }
    }
}

@Composable
private fun StandByTransportRow(
    isPlaying: Boolean,
    tint: Color,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .border(1.dp, tint.copy(alpha = 0.28f), CircleShape)
                .clickable(onClick = onPrev),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = tint)
        }
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .border(1.25.dp, tint.copy(alpha = 0.55f), CircleShape)
                .clickable(onClick = onPlayPause),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (isPlaying) "Pause" else "Play",
                tint = tint,
                modifier = Modifier.size(30.dp)
            )
        }
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .border(1.dp, tint.copy(alpha = 0.28f), CircleShape)
                .clickable(onClick = onNext),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = tint)
        }
    }
}

@Composable
private fun StandByQuickPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    active: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(24.dp))
            .border(
                width = 1.dp,
                color = if (active) tint.copy(alpha = 0.7f) else tint.copy(alpha = 0.25f),
                shape = RoundedCornerShape(24.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp))
        Text(
            text = label,
            color = tint,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
