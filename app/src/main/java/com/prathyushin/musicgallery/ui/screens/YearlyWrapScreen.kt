package com.prathyushin.musicgallery.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.YearlyWrapData
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.ArtworkPalette
import com.prathyushin.musicgallery.ui.components.ArtworkRepository
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

private const val TOTAL_SLIDES = 7
private const val SLIDE_DURATION_MS = 6500L

@Composable
fun YearlyWrapScreen(
    wrap: YearlyWrapData,
    allTracks: List<Track>,
    accentColor: Color,
    onClose: () -> Unit,
    onPlayTracks: (List<Track>, Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentSlide by remember { mutableIntStateOf(0) }
    var isPaused by remember { mutableStateOf(false) }
    var slideProgress by remember { mutableFloatStateOf(0f) }
    var isSharing by remember { mutableStateOf(false) }

    var topTrackPalette by remember { mutableStateOf(ArtworkPalette.Default) }
    val topSong = wrap.topTracks.firstOrNull()?.track
    LaunchedEffect(topSong?.id) {
        if (topSong != null) {
            topTrackPalette = ArtworkRepository.extractPalette(context, topSong)
        }
    }

    // Auto-advance story timer (pauses on press-and-hold or on final poster slide)
    LaunchedEffect(currentSlide, isPaused) {
        if (currentSlide >= TOTAL_SLIDES - 1) {
            slideProgress = 1f
            return@LaunchedEffect
        }
        val stepMs = 40L
        while (slideProgress < 1f) {
            if (!isPaused) {
                slideProgress = (slideProgress + stepMs.toFloat() / SLIDE_DURATION_MS).coerceAtMost(1f)
            }
            delay(stepMs)
        }
        if (currentSlide < TOTAL_SLIDES - 1) {
            currentSlide++
            slideProgress = 0f
        }
    }

    val slideThemeColors = remember(currentSlide, accentColor, topTrackPalette) {
        when (currentSlide) {
            0 -> Color(0xFF7C3AED) to Color(0xFFEC4899)
            1 -> Color(0xFF06B6D4) to Color(0xFF3B82F6)
            2 -> topTrackPalette.accent to topTrackPalette.secondaryGlow
            3 -> Color(0xFFF43F5E) to Color(0xFFF59E0B)
            4 -> Color(0xFF10B981) to Color(0xFF06B6D4)
            5 -> Color(0xFF8B5CF6) to Color(0xFF14B8A6)
            else -> accentColor to Color(0xFFA855F7)
        }
    }
    val primaryGlow by animateColorAsState(slideThemeColors.first, tween(700), label = "wrapPrimary")
    val secondaryGlow by animateColorAsState(slideThemeColors.second, tween(700), label = "wrapSecondary")

    val infinite = rememberInfiniteTransition(label = "wrapOrbit")
    val orbit by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(tween(14000, easing = LinearEasing), RepeatMode.Restart),
        label = "orbitAngle"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF07070B))
            .pointerInput(currentSlide) {
                detectTapGestures(
                    onPress = {
                        isPaused = true
                        tryAwaitRelease()
                        isPaused = false
                    },
                    onTap = { offset ->
                        if (offset.x < size.width * 0.30f) {
                            if (currentSlide > 0) {
                                currentSlide--
                                slideProgress = 0f
                            }
                        } else if (offset.x > size.width * 0.65f) {
                            if (currentSlide < TOTAL_SLIDES - 1) {
                                currentSlide++
                                slideProgress = 0f
                            }
                        }
                    }
                )
            }
    ) {
        // Dynamic animated morphing mesh gradient background
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx1 = size.width * (0.28f + 0.14f * cos(orbit))
            val cy1 = size.height * (0.25f + 0.10f * sin(orbit))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(primaryGlow.copy(alpha = 0.44f), Color.Transparent),
                    center = Offset(cx1, cy1),
                    radius = size.maxDimension * 0.65f
                ),
                center = Offset(cx1, cy1),
                radius = size.maxDimension * 0.65f
            )

            val cx2 = size.width * (0.74f + 0.12f * sin(orbit))
            val cy2 = size.height * (0.72f + 0.12f * cos(orbit))
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(secondaryGlow.copy(alpha = 0.36f), Color.Transparent),
                    center = Offset(cx2, cy2),
                    radius = size.maxDimension * 0.60f
                ),
                center = Offset(cx2, cy2),
                radius = size.maxDimension * 0.60f
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            // Segmented Story Progress Bars
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                for (i in 0 until TOTAL_SLIDES) {
                    val segFraction = when {
                        i < currentSlide -> 1f
                        i == currentSlide -> slideProgress
                        else -> 0f
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.5.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f))
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .fillMaxWidth(segFraction)
                                .clip(CircleShape)
                                .background(Color.White)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Top bar: label + close button
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = MusicGalleryIcons.ListeningInsights,
                        contentDescription = null,
                        tint = primaryGlow,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "MUSIC GALLERY · ${wrap.year} WRAP",
                        style = MaterialTheme.typography.labelSmall.copy(
                            letterSpacing = 0.2.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close Wrap-Up", tint = Color.White)
                }
            }

            // Slide Content
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AnimatedContent(
                    targetState = currentSlide,
                    transitionSpec = {
                        (fadeIn(tween(420)) + slideInVertically(tween(420)) { it / 14 })
                            .togetherWith(fadeOut(tween(260)))
                    },
                    label = "wrapSlideContent"
                ) { slide ->
                    when (slide) {
                        0 -> WrapIntroSlide(wrap, primaryGlow)
                        1 -> WrapTimeSlide(wrap, primaryGlow, secondaryGlow)
                        2 -> WrapTopSongSlide(wrap, primaryGlow) { track ->
                            onPlayTracks(listOf(track), 0)
                        }
                        3 -> WrapTopSongsListSlide(wrap, primaryGlow) {
                            val q = wrap.topTracks.map { it.track }
                            if (q.isNotEmpty()) onPlayTracks(q, 0)
                        }
                        4 -> WrapArtistsAndAlbumSlide(wrap, primaryGlow, allTracks, onPlayTracks)
                        5 -> WrapSonicSignatureSlide(wrap, primaryGlow, secondaryGlow)
                        else -> WrapFinalePosterSlide(
                            wrap = wrap,
                            accentColor = primaryGlow,
                            isSharing = isSharing,
                            onShare = {
                                if (!isSharing) {
                                    isSharing = true
                                    scope.launch {
                                        runCatching {
                                            WrapPosterRenderer.sharePoster(context, wrap, primaryGlow.toArgb())
                                        }
                                        isSharing = false
                                    }
                                }
                            },
                            onPlayTopMix = {
                                val q = wrap.topTracks.map { it.track }
                                if (q.isNotEmpty()) onPlayTracks(q, 0)
                            }
                        )
                    }
                }
            }

            // Bottom subtle navigation hint
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (currentSlide > 0) "‹ Tap left" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.45f)
                )
                Text(
                    text = "${currentSlide + 1} / $TOTAL_SLIDES",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White.copy(alpha = 0.65f)
                )
                Text(
                    text = if (currentSlide < TOTAL_SLIDES - 1) "Tap right ›" else "Hold to pause",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.45f)
                )
            }
        }
    }
}

@Composable
private fun WrapIntroSlide(wrap: YearlyWrapData, glow: Color) {
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }

    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 24.dp),
        verticalArrangement = Arrangement.Center
    ) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn(tween(600)) + scaleIn(tween(600), initialScale = 0.85f)
        ) {
            Column {
                Text(
                    text = wrap.year.toString(),
                    fontSize = 86.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-3).sp,
                    color = glow
                )
                Spacer(Modifier.height(6.dp))
                val ownerLine = if (wrap.userName.isNotBlank()) {
                    "${wrap.userName},\nhere is your year\nin sound."
                } else {
                    "Here is your\nyear in sound."
                }
                Text(
                    text = ownerLine,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontWeight = FontWeight.Bold,
                        lineHeight = 42.sp
                    ),
                    color = Color.White
                )
                Spacer(Modifier.height(20.dp))
                LiquidGlassContainer(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(18.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("${wrap.tracksPlayed}", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                            Text("total plays", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                        }
                        Column {
                            Text("${wrap.uniqueTracks}", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                            Text("unique songs", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                        }
                        Column {
                            Text("${wrap.uniqueArtists}", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                            Text("artists", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrapTimeSlide(wrap: YearlyWrapData, primary: Color, secondary: Color) {
    var startAnim by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { startAnim = true }

    val animatedMinutes by animateIntAsState(
        targetValue = if (startAnim) wrap.minutesPlayed.toInt() else 0,
        animationSpec = tween(1100, easing = FastOutSlowInEasing),
        label = "animMins"
    )
    val maxMonthMin = (wrap.monthlyMinutes.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)

    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "TIME IN YOUR HEADPHONES",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
            color = primary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "$animatedMinutes",
            fontSize = 68.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "minutes listened (${wrap.hoursPlayed} hours) across ${wrap.activeDays} active days",
            style = MaterialTheme.typography.titleMedium,
            color = Color.White.copy(alpha = 0.82f)
        )
        Spacer(Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassContainer(Modifier.weight(1f), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text("${wrap.longestStreakDays} days", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = secondary)
                    Text("longest streak", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                }
            }
            LiquidGlassContainer(Modifier.weight(1f), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(14.dp)) {
                    Text(wrap.peakMonthLabel, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("peak month (${wrap.peakMonthMinutes}m)", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        LiquidGlassContainer(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(16.dp)) {
                Text(
                    text = "MONTH BY MONTH",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextSecondary
                )
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().height(110.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    wrap.monthlyMinutes.forEach { (monthShort, mins) ->
                        val targetFraction = if (startAnim) (mins.toFloat() / maxMonthMin.toFloat()).coerceIn(0.06f, 1f) else 0.06f
                        val barFraction by animateFloatAsState(
                            targetValue = targetFraction,
                            animationSpec = tween(900, easing = FastOutSlowInEasing),
                            label = "bar_$monthShort"
                        )
                        val isPeak = mins == maxMonthMin && mins > 0L
                        Column(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            verticalArrangement = Arrangement.Bottom,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .fillMaxHeight(barFraction * 0.78f)
                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                    .background(if (isPeak) primary else Color.White.copy(alpha = 0.28f))
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = monthShort.take(1),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isPeak) primary else LiquidColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WrapTopSongSlide(
    wrap: YearlyWrapData,
    glow: Color,
    onPlayTrack: (Track) -> Unit
) {
    val top = wrap.topTracks.firstOrNull()
    var revealed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { revealed = true }

    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "YOUR #1 SONG OF ${wrap.year}",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
            color = glow
        )
        Spacer(Modifier.height(22.dp))

        if (top == null) {
            Text("Play music to reveal your #1 song.", color = Color.White.copy(alpha = 0.75f))
        } else {
            AnimatedVisibility(
                visible = revealed,
                enter = scaleIn(tween(650), initialScale = 0.78f) + fadeIn(tween(500))
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        modifier = Modifier
                            .size(236.dp)
                            .clip(RoundedCornerShape(32.dp))
                            .border(2.dp, glow.copy(alpha = 0.7f), RoundedCornerShape(32.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        TrackArtwork(track = top.track, size = 236.dp, cornerRadius = 32.dp)
                    }
                    Spacer(Modifier.height(22.dp))
                    Text(
                        text = top.track.title,
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        textAlign = TextAlign.Center,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = top.track.artist,
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.78f)
                    )
                    Spacer(Modifier.height(14.dp))
                    val minsOnTrack = (top.track.durationMs * top.playCount) / 60_000L
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(glow.copy(alpha = 0.25f))
                            .padding(horizontal = 16.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Played ${top.playCount} times · ${minsOnTrack}m",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable { onPlayTrack(top.track) }
                            .padding(horizontal = 22.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Play #1 Song", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun WrapTopSongsListSlide(
    wrap: YearlyWrapData,
    glow: Color,
    onPlayMix: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 14.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "TOP 5 ON REPEAT",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
            color = glow
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "The soundtrack of ${wrap.year}",
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Spacer(Modifier.height(18.dp))

        if (wrap.topTracks.isEmpty()) {
            Text("No tracks played yet this year.", color = LiquidColors.TextSecondary)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                wrap.topTracks.forEachIndexed { index, item ->
                    LiquidGlassContainer(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (index == 0) glow else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.width(28.dp),
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.width(6.dp))
                            TrackArtwork(track = item.track, size = 48.dp, cornerRadius = 12.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = item.track.title,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.track.artist,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${item.playCount}x",
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = glow
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier
                    .align(Alignment.CenterHorizontally)
                    .clip(CircleShape)
                    .background(glow)
                    .clickable(onClick = onPlayMix)
                    .padding(horizontal = 22.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("Play Top ${wrap.year} Mix", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun WrapArtistsAndAlbumSlide(
    wrap: YearlyWrapData,
    glow: Color,
    allTracks: List<Track>,
    onPlayTracks: (List<Track>, Int) -> Unit
) {
    val topArtist = wrap.topArtists.firstOrNull()
    val topAlbum = wrap.topAlbums.firstOrNull()

    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 14.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "TOP ARTISTS & ALBUM",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
            color = glow
        )
        Spacer(Modifier.height(10.dp))

        if (topArtist != null) {
            val sample = allTracks.firstOrNull { it.artist.equals(topArtist.artist, ignoreCase = true) }
            LiquidGlassContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        val list = allTracks.filter { it.artist.equals(topArtist.artist, ignoreCase = true) }
                        if (list.isNotEmpty()) onPlayTracks(list, 0)
                    },
                shape = RoundedCornerShape(24.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackArtwork(track = sample, size = 72.dp, cornerRadius = 36.dp, modifier = Modifier.clip(CircleShape))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("#1 ARTIST", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = glow)
                        Text(topArtist.artist, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${topArtist.playCount} plays this year", style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        wrap.topArtists.drop(1).forEachIndexed { idx, artist ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp, horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${idx + 2}.  ${artist.artist}",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = "${artist.playCount} plays",
                    style = MaterialTheme.typography.labelMedium,
                    color = LiquidColors.TextSecondary
                )
            }
        }

        if (topAlbum != null) {
            Spacer(Modifier.height(16.dp))
            LiquidGlassContainer(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackArtwork(track = topAlbum.sampleTrack, size = 54.dp, cornerRadius = 14.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("#1 ALBUM", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = glow)
                        Text(topAlbum.album, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${topAlbum.artist} · ${topAlbum.playCount} plays", style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun WrapSonicSignatureSlide(wrap: YearlyWrapData, primary: Color, secondary: Color) {
    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 16.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Rounded.GraphicEq, null, tint = primary, modifier = Modifier.size(38.dp))
        Spacer(Modifier.height(10.dp))
        Text(
            text = "YOUR SONIC SIGNATURE",
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
            color = primary
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = wrap.listenerRhythmLabel,
            style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
            color = Color.White
        )
        Spacer(Modifier.height(18.dp))

        LiquidGlassContainer(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                SignatureStatRow("Peak listening window", wrap.peakHourLabel, primary)
                SignatureStatRow("Albums explored", "${wrap.uniqueAlbums} albums", secondary)
                wrap.avgEnergyProxy?.let { energy ->
                    val pct = (energy * 100).toInt().coerceIn(0, 100)
                    SignatureStatRow("Measured acoustic energy", "$pct / 100", primary)
                }
                wrap.avgRmsDb?.let { rms ->
                    SignatureStatRow("Average loudness", String.format("%.1f dBFS", rms), secondary)
                }
            }
        }
    }
}

@Composable
private fun SignatureStatRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = LiquidColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = color)
    }
}

@Composable
private fun WrapFinalePosterSlide(
    wrap: YearlyWrapData,
    accentColor: Color,
    isSharing: Boolean,
    onShare: () -> Unit,
    onPlayTopMix: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        LiquidGlassContainer(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp)
        ) {
            Column(Modifier.padding(18.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "${wrap.year} REPLAY",
                            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
                            color = accentColor
                        )
                        Text(
                            text = if (wrap.userName.isNotBlank()) "${wrap.userName}'s Wrap" else "Your Wrap",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                    TrackArtwork(track = wrap.topTracks.firstOrNull()?.track, size = 56.dp, cornerRadius = 14.dp)
                }

                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Column {
                        Text("${wrap.minutesPlayed}", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                        Text("MINUTES", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                    }
                    Column {
                        Text("${wrap.uniqueArtists}", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = Color.White)
                        Text("ARTISTS", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                    }
                    Column {
                        Text(wrap.peakMonthLabel.take(3).uppercase(), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold), color = accentColor)
                        Text("PEAK MONTH", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text("TOP ARTISTS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = accentColor)
                        Spacer(Modifier.height(6.dp))
                        (0 until 5).forEach { i ->
                            val name = wrap.topArtists.getOrNull(i)?.artist ?: "—"
                            Text("${i + 1}. $name", style = MaterialTheme.typography.bodySmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Text("TOP SONGS", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = accentColor)
                        Spacer(Modifier.height(6.dp))
                        (0 until 5).forEach { i ->
                            val title = wrap.topTracks.getOrNull(i)?.track?.title ?: "—"
                            Text("${i + 1}. $title", style = MaterialTheme.typography.bodySmall, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(Color.White)
                    .clickable(enabled = !isSharing, onClick = onShare),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Share, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isSharing) "Rendering…" else "Share Poster", color = Color.Black, fontWeight = FontWeight.Bold)
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(accentColor)
                    .clickable(onClick = onPlayTopMix),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.PlayArrow, null, tint = Color.Black, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(4.dp))
                Text("Play Mix", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}
