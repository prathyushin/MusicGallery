package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Book
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.SpeakerGroup
import androidx.compose.material.icons.rounded.SpatialAudio
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.AudiobookStudioEngine
import com.prathyushin.musicgallery.data.MgThemeEngine
import com.prathyushin.musicgallery.data.MgThemePackage
import com.prathyushin.musicgallery.data.ScrobbleQueueEngine
import com.prathyushin.musicgallery.ecosystem.LanSyncAndMeshEngine
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.platform.AppFunctionCommand
import com.prathyushin.musicgallery.platform.AppFunctionsBridge
import com.prathyushin.musicgallery.platform.SystemHealthSnapshot
import com.prathyushin.musicgallery.playback.AudiophileDspEngine
import com.prathyushin.musicgallery.playback.AuracastBroadcastManager
import com.prathyushin.musicgallery.playback.BuiltInIrProfile
import com.prathyushin.musicgallery.playback.EarCalibrationPoint
import com.prathyushin.musicgallery.playback.EarSide
import com.prathyushin.musicgallery.playback.LoopRollDivision
import com.prathyushin.musicgallery.playback.SpatialAmbientStageEngine
import com.prathyushin.musicgallery.playback.SpatialAudioEngine
import com.prathyushin.musicgallery.playback.SpatialOrbType
import com.prathyushin.musicgallery.playback.StemChannel
import com.prathyushin.musicgallery.playback.StemRemixEngine
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.adaptive.rememberAdaptiveWindowState
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

private enum class StudioTab(val label: String) {
    STAGE("Stage & Air"),
    WORLD("World & Globe"),
    REMIX("Remix & Glass"),
    AUDIOPHILE("Audiophile"),
    ECOSYSTEM("LAN & OS")
}

@Composable
fun StudioHubScreen(
    tracks: List<Track>,
    currentTrack: Track?,
    accentColor: Color,
    spatialAudioEngine: SpatialAudioEngine,
    auracastManager: AuracastBroadcastManager,
    lanEngine: LanSyncAndMeshEngine,
    systemHealth: SystemHealthSnapshot,
    onRunAppFunction: (AppFunctionCommand) -> Unit,
    onPlayTrack: (Track) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeTab by remember { mutableStateOf(StudioTab.STAGE) }
    var forceTabletop by remember { mutableStateOf(false) }
    val adaptive = rememberAdaptiveWindowState(forceTabletopPreview = forceTabletop)

    val spatialState by spatialAudioEngine.state.collectAsState()
    val auracastState by auracastManager.state.collectAsState()
    val lanState by lanEngine.state.collectAsState()
    val orbs by SpatialAmbientStageEngine.orbs.collectAsState()
    val remixState by StemRemixEngine.state.collectAsState()

    var selectedTheme by remember { mutableStateOf(MgThemeEngine.BUILT_IN_THEMES.first()) }
    var themeSharePreview by remember { mutableStateOf<String?>(null) }
    var selectedIr by remember { mutableStateOf(BuiltInIrProfile.BYPASS) }
    var irWetMix by remember { mutableFloatStateOf(0.32f) }
    var scrobbleEnabled by remember { mutableStateOf(false) }
    var earThresholds by remember {
        mutableStateOf(
            AudiophileDspEngine.CALIBRATION_FREQUENCIES.associateWith { 10f to 10f }
        )
    }
    var eqProfileSummary by remember { mutableStateOf<String?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val audiobooks = remember(tracks) { AudiobookStudioEngine.discoverAudiobooks(tracks) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
    ) {
        val isLightStudio = LiquidColors.isLightMode
        val studioChromeFill = if (isLightStudio) LiquidColors.SurfaceElevated.copy(alpha = 0.90f) else Color(0xFF1A1D24).copy(alpha = 0.86f)
        val studioChromeBorder = if (isLightStudio) LiquidColors.GlassBorder else Color.White.copy(alpha = 0.14f)
        val studioPillFill = if (isLightStudio) LiquidColors.SurfaceElevated else Color(0xFF15181F)
        val studioPillBorder = if (isLightStudio) LiquidColors.GlassBorder.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.06f)

        // Unified Settings-style Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(studioChromeFill)
                    .border(0.75.dp, studioChromeBorder, CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = LiquidColors.TextPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Liquid Glass Studio",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Spatial · Sonic Globe · Remix · Audiophile · LAN",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (adaptive.isTabletopCandidate) accentColor else studioPillFill)
                    .border(
                        width = 0.75.dp,
                        color = if (adaptive.isTabletopCandidate) Color.Transparent else studioPillBorder,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { forceTabletop = !forceTabletop }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (adaptive.isTabletopCandidate) "Tabletop On" else "Tabletop",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (adaptive.isTabletopCandidate) LiquidColors.contentOnAccent(accentColor) else LiquidColors.TextPrimary,
                    maxLines = 1
                )
            }
        }

        // Sleek Pill Tabs
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            StudioTab.entries.forEach { tab ->
                val selected = activeTab == tab
                Box(
                    modifier = Modifier
                        .heightIn(min = 36.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (selected) accentColor else studioPillFill)
                        .border(
                            width = 0.75.dp,
                            color = if (selected) Color.Transparent else studioPillBorder,
                            shape = RoundedCornerShape(14.dp)
                        )
                        .clickable { activeTab = tab }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (selected) LiquidColors.contentOnAccent(accentColor) else LiquidColors.TextPrimary,
                        maxLines = 1
                    )
                }
            }
        }

        statusBanner?.let { msg ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(accentColor.copy(alpha = 0.16f))
                    .border(1.dp, accentColor.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text(msg, color = accentColor, style = MaterialTheme.typography.labelMedium)
            }
        }

        // Foldable Tabletop Dual-Pane Split Preview
        if (adaptive.isTabletopCandidate) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(accentColor.copy(alpha = 0.18f), Color(0xFF141824))
                        )
                    )
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .padding(14.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Layers, null, tint = accentColor, modifier = Modifier.size(26.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "Foldable Tabletop Mode (${adaptive.widthClass.name})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            currentTrack?.let { "Upper Deck: ${it.title} · Lower Deck: Live Mixing Console" }
                                ?: "Upper Deck: Visual Turntable · Lower Deck: Live Mixing Console",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize().navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            when (activeTab) {
                StudioTab.WORLD -> {
                    item {
                        WorldStudioSection(
                            localTracks = tracks,
                            accentColor = accentColor,
                            onPlayTrack = onPlayTrack,
                            onStatusMessage = { statusBanner = it }
                        )
                    }
                }
                StudioTab.STAGE -> {
                    item {
                        StudioCard("3D SPATIAL AUDIO & HEAD TRACKING", accentColor) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        spatialState.immersiveLevel,
                                        color = LiquidColors.TextPrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Head yaw: ${spatialState.yawDegrees.roundToInt()}° · Drag or enable sensor",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Switch(
                                    checked = spatialState.headTrackingActive,
                                    onCheckedChange = { spatialAudioEngine.setHeadTrackingActive(it) }
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            // Interactive 3D Soundstage Canvas
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(180.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0xFF0A0D14))
                                    .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                            ) {
                                Canvas(Modifier.fillMaxSize()) {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    val r = size.minDimension * 0.42f
                                    drawCircle(accentColor.copy(alpha = 0.14f), r, Offset(cx, cy))
                                    drawCircle(accentColor.copy(alpha = 0.22f), r * 0.55f, Offset(cx, cy))
                                    drawCircle(Color.White, 8.dp.toPx(), Offset(cx, cy))
                                    SpatialAudioEngine.DEFAULT_SOUNDSTAGE_NODES.forEach { node ->
                                        val (nx, ny) = SpatialAudioEngine.projectNode(node, spatialState.yawDegrees)
                                        val px = cx + nx * r
                                        val py = cy + ny * r
                                        drawLine(
                                            accentColor.copy(alpha = 0.28f),
                                            Offset(cx, cy),
                                            Offset(px, py),
                                            strokeWidth = 2f
                                        )
                                        drawCircle(accentColor, 11.dp.toPx(), Offset(px, py))
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Slider(
                                value = spatialState.yawDegrees,
                                onValueChange = { spatialAudioEngine.setManualHeadYaw(it) },
                                valueRange = -180f..180f,
                                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                            )
                            OutlinedButton(onClick = { spatialAudioEngine.recenterHead() }) {
                                Text("Recenter Soundstage")
                            }
                        }
                    }

                    item {
                        StudioCard("2D BINAURAL SPATIAL AMBIENT ORBS", accentColor) {
                            Text(
                                "Tap orbs to toggle, drag around the center listener to pan stereo & distance.",
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                orbs.forEach { orb ->
                                    FilterChip(
                                        selected = orb.enabled,
                                        onClick = { SpatialAmbientStageEngine.toggleOrb(orb.type) },
                                        label = { Text(orb.type.label) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            var draggedType by remember { mutableStateOf<SpatialOrbType?>(null) }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(200.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Color(0xFF0A0D14))
                                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(18.dp))
                                    .pointerInput(orbs) {
                                        detectDragGestures(
                                            onDragStart = { start ->
                                                val w = size.width.toFloat().coerceAtLeast(1f)
                                                val h = size.height.toFloat().coerceAtLeast(1f)
                                                val nx = (start.x / w) * 2f - 1f
                                                val ny = (start.y / h) * 2f - 1f
                                                draggedType = orbs.minByOrNull {
                                                    kotlin.math.hypot((it.x - nx).toDouble(), (it.y - ny).toDouble())
                                                }?.type
                                            },
                                            onDragEnd = { draggedType = null },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                val t = draggedType ?: return@detectDragGestures
                                                val w = size.width.toFloat().coerceAtLeast(1f)
                                                val h = size.height.toFloat().coerceAtLeast(1f)
                                                val nx = (change.position.x / w) * 2f - 1f
                                                val ny = (change.position.y / h) * 2f - 1f
                                                SpatialAmbientStageEngine.moveOrb(t, nx, ny)
                                            }
                                        )
                                    }
                            ) {
                                Canvas(Modifier.fillMaxSize()) {
                                    val cx = size.width / 2f
                                    val cy = size.height / 2f
                                    drawCircle(Color.White.copy(alpha = 0.12f), size.minDimension * 0.42f, Offset(cx, cy))
                                    drawCircle(Color.White, 7.dp.toPx(), Offset(cx, cy))
                                    orbs.forEach { orb ->
                                        val px = cx + orb.x * (size.width * 0.42f)
                                        val py = cy + orb.y * (size.height * 0.42f)
                                        val c = Color(orb.type.colorHex)
                                        drawCircle(
                                            color = if (orb.enabled) c.copy(alpha = 0.35f) else c.copy(alpha = 0.10f),
                                            radius = if (orb.enabled) 24.dp.toPx() else 14.dp.toPx(),
                                            center = Offset(px, py)
                                        )
                                        drawCircle(
                                            color = if (orb.enabled) c else c.copy(alpha = 0.45f),
                                            radius = 10.dp.toPx(),
                                            center = Offset(px, py)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        StudioCard("AURACAST SILENT-DISCO BROADCAST", accentColor) {
                            Text(
                                auracastState.statusMessage,
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        if (auracastState.isBroadcasting) {
                                            auracastManager.stopBroadcast()
                                        } else {
                                            auracastManager.startBroadcast()
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
                                ) {
                                    Icon(Icons.Rounded.BluetoothAudio, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (auracastState.isBroadcasting) "Stop Broadcast" else "Start Silent Disco")
                                }
                            }
                            if (auracastState.isBroadcasting) {
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "Join Code: ${auracastState.broadcastCode}",
                                    color = accentColor,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "QR Payload: ${auracastState.qrJoinPayload}",
                                    color = LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                                Text(
                                    "NFC URI: ${auracastState.nfcJoinUri}",
                                    color = LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                StudioTab.REMIX -> {
                    item {
                        StudioCard("4-STEM LIVE REMIX DECK", accentColor) {
                            StemChannel.entries.forEach { stem ->
                                val gain = when (stem) {
                                    StemChannel.VOCALS -> remixState.vocalsGain
                                    StemChannel.DRUMS -> remixState.drumsGain
                                    StemChannel.BASS -> remixState.bassGain
                                    StemChannel.MELODY -> remixState.melodyGain
                                }
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        stem.label,
                                        modifier = Modifier.width(64.dp),
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Slider(
                                        value = gain,
                                        onValueChange = { StemRemixEngine.setStemGain(stem, it) },
                                        valueRange = 0f..1.5f,
                                        modifier = Modifier.weight(1f),
                                        colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                                    )
                                    FilterChip(
                                        selected = remixState.soloStem == stem,
                                        onClick = { StemRemixEngine.toggleSolo(stem) },
                                        label = { Text("S") }
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("Beat-Synced Loop Roll", color = LiquidColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                LoopRollDivision.entries.forEach { div ->
                                    FilterChip(
                                        selected = remixState.loopRoll == div,
                                        onClick = { StemRemixEngine.setLoopRoll(div) },
                                        label = { Text(div.label) }
                                    )
                                }
                            }
                        }
                    }

                    item {
                        StudioCard("XY LIQUID GLASS FX PAD & WAV EXPORT", accentColor) {
                            Text(
                                "X: Filter Sweep (${(remixState.xyFilterSweep * 100).roundToInt()}%) · Y: Echo/Reverb (${(remixState.xyReverbTail * 100).roundToInt()}%)",
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(8.dp))
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(
                                        Brush.radialGradient(
                                            listOf(accentColor.copy(alpha = 0.25f), Color(0xFF0A0D14))
                                        )
                                    )
                                    .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(18.dp))
                                    .pointerInput(Unit) {
                                        detectDragGestures { change, _ ->
                                            change.consume()
                                            val x = ((change.position.x / size.width.coerceAtLeast(1)) * 2f - 1f).coerceIn(-1f, 1f)
                                            val y = (1f - (change.position.y / size.height.coerceAtLeast(1))).coerceIn(0f, 1f)
                                            StemRemixEngine.setXyPad(x, y)
                                        }
                                    }
                            ) {
                                Canvas(Modifier.fillMaxSize()) {
                                    val px = ((remixState.xyFilterSweep + 1f) * 0.5f) * size.width
                                    val py = (1f - remixState.xyReverbTail) * size.height
                                    drawLine(Color.White.copy(alpha = 0.12f), Offset(size.width / 2f, 0f), Offset(size.width / 2f, size.height))
                                    drawLine(Color.White.copy(alpha = 0.12f), Offset(0f, size.height / 2f), Offset(size.width, size.height / 2f))
                                    drawCircle(accentColor.copy(alpha = 0.3f), 26.dp.toPx(), Offset(px, py))
                                    drawCircle(accentColor, 11.dp.toPx(), Offset(px, py))
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val dir = File(context.filesDir, "mixes")
                                        val out = StemRemixEngine.exportMixSnapshotWav(dir, currentTrack?.title ?: "live_mix")
                                        statusBanner = "Exported WAV mix: ${out.name} (${out.length() / 1024} KB)"
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
                                ) {
                                    Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Record WAV Mix")
                                }
                                OutlinedButton(onClick = { StemRemixEngine.resetAll() }) {
                                    Text("Reset")
                                }
                            }
                        }
                    }

                    item {
                        StudioCard("GLASS & VINYL SKIN STUDIO (.MGTHEME)", accentColor) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MgThemeEngine.BUILT_IN_THEMES.forEach { preset ->
                                    FilterChip(
                                        selected = selectedTheme.id == preset.id,
                                        onClick = { selectedTheme = preset },
                                        label = { Text(preset.name) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Blur: ${selectedTheme.glassBlurDp.roundToInt()}dp · Refraction: ${(selectedTheme.refractionStrength * 100).roundToInt()}% · Corners: ${selectedTheme.cornerRadiusDp}dp",
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Slider(
                                value = selectedTheme.refractionStrength,
                                onValueChange = { selectedTheme = selectedTheme.copy(refractionStrength = it) },
                                valueRange = 0f..1f,
                                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                            )
                            Button(
                                onClick = {
                                    themeSharePreview = MgThemeEngine.toShareCode(selectedTheme)
                                    statusBanner = "Generated portable .mgtheme share link for ${selectedTheme.name}"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
                            ) {
                                Icon(Icons.Rounded.QrCode2, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export .mgtheme Share Code")
                            }
                            themeSharePreview?.let { code ->
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    code.take(96) + "…",
                                    color = LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                StudioTab.AUDIOPHILE -> {
                    item {
                        StudioCard("EAR-CALIBRATION HEARING TEST & EQ", accentColor) {
                            Text(
                                "Test Left & Right ears independently across 6 audiometric bands to build a custom Parametric EQ compensation curve.",
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(8.dp))
                            AudiophileDspEngine.CALIBRATION_FREQUENCIES.forEach { freq ->
                                val (lVal, rVal) = earThresholds[freq] ?: (10f to 10f)
                                Row(
                                    Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${freq}Hz", color = LiquidColors.TextPrimary, modifier = Modifier.width(56.dp))
                                    OutlinedButton(onClick = {
                                        scope.launch { AudiophileDspEngine.playCalibrationTone(freq, EarSide.LEFT) }
                                    }) { Text("L Tone") }
                                    OutlinedButton(onClick = {
                                        scope.launch { AudiophileDspEngine.playCalibrationTone(freq, EarSide.RIGHT) }
                                    }) { Text("R Tone") }
                                    Text(
                                        "${lVal.roundToInt()}/${rVal.roundToInt()}dB",
                                        color = accentColor,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                                Slider(
                                    value = lVal,
                                    onValueChange = { nv ->
                                        earThresholds = earThresholds + (freq to (nv to rVal))
                                    },
                                    valueRange = 0f..30f,
                                    colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                                )
                            }
                            Button(
                                onClick = {
                                    val pts = earThresholds.map { (f, lr) -> EarCalibrationPoint(f, lr.first, lr.second) }
                                    val prof = AudiophileDspEngine.computePersonalizedEq(pts)
                                    val curve = prof.bandGainDb.entries.joinToString(" · ") { "${it.key}Hz:${"%+.1f".format(it.value)}dB" }
                                    eqProfileSummary = "Calibrated EQ: $curve"
                                    statusBanner = "Personalized Ear-Calibration EQ applied!"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
                            ) {
                                Icon(Icons.Rounded.Hearing, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Generate Personalized EQ")
                            }
                            eqProfileSummary?.let {
                                Spacer(Modifier.height(6.dp))
                                Text(it, color = accentColor, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    item {
                        StudioCard("IMPULSE RESPONSE (.WAV IR) CONVOLUTION", accentColor) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                BuiltInIrProfile.entries.forEach { prof ->
                                    FilterChip(
                                        selected = selectedIr == prof,
                                        onClick = { selectedIr = prof },
                                        label = { Text(prof.label) }
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "${selectedIr.subtitle} · Wet Mix: ${(irWetMix * 100).roundToInt()}%",
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Slider(
                                value = irWetMix,
                                onValueChange = { irWetMix = it },
                                valueRange = 0f..0.85f,
                                colors = SliderDefaults.colors(thumbColor = accentColor, activeTrackColor = accentColor)
                            )
                        }
                    }

                    item {
                        StudioCard("AUDIOBOOK STUDIO (.M4B & SMART REWIND)", accentColor) {
                            Text(
                                "Smart Rewind-on-Resume (3s–8s) & offline chapter recaps. Found ${audiobooks.size} long-form books on device.",
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(8.dp))
                            if (audiobooks.isEmpty()) {
                                Text(
                                    "Add .m4b or 20+ minute audio files to unlock chapter navigation & Catch Me Up recaps.",
                                    color = LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.labelMedium
                                )
                            } else {
                                audiobooks.take(5).forEach { book ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable { onPlayTrack(book.track) }
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Book, null, tint = accentColor)
                                        Spacer(Modifier.width(10.dp))
                                        Column(Modifier.weight(1f)) {
                                            Text(book.track.title, color = LiquidColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${book.chapters.size} chapters · ${if (book.isM4bNative) ".m4b native" else "long-form"}", color = LiquidColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                                        }
                                        Icon(Icons.Rounded.PlayArrow, "Play", tint = accentColor)
                                    }
                                }
                            }
                        }
                    }

                    item {
                        StudioCard("PRIVACY-FIRST OFFLINE SCROBBLING", accentColor) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text("ListenBrainz / Last.fm Offline Queue", color = LiquidColors.TextPrimary, fontWeight = FontWeight.Medium)
                                    Text("Queued listens: ${ScrobbleQueueEngine.pendingCount()} (zero tracking when off)", color = LiquidColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                                }
                                Switch(checked = scrobbleEnabled, onCheckedChange = { scrobbleEnabled = it })
                            }
                        }
                    }
                }

                StudioTab.ECOSYSTEM -> {
                    item {
                        StudioCard("ZERO-CLOUD LAN SYNC & SPEAKER MESH", accentColor) {
                            Text(
                                lanState.statusText,
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Text(
                                "Local IP: ${lanState.localIp} · mDNS: ${LanSyncAndMeshEngine.SERVICE_TYPE}",
                                color = accentColor,
                                style = MaterialTheme.typography.labelSmall
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { lanEngine.toggleLanSync() },
                                    colors = ButtonDefaults.buttonColors(containerColor = accentColor, contentColor = Color.Black)
                                ) {
                                    Icon(Icons.Rounded.Devices, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (lanState.lanSyncActive) "Stop LAN Sync" else "Start LAN Sync")
                                }
                                OutlinedButton(onClick = { lanEngine.toggleSpeakerMesh() }) {
                                    Icon(Icons.Rounded.SpeakerGroup, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (lanState.speakerMeshActive) "Stop Mesh" else "Speaker Mesh")
                                }
                            }
                        }
                    }

                    item {
                        StudioCard("ANDROID 17 APPFUNCTIONS (HANDS-FREE)", accentColor) {
                            Text(
                                "System-wide routines triggerable from Gemini overlay, OS shortcuts, or deep links:",
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Spacer(Modifier.height(8.dp))
                            AppFunctionsBridge.REGISTERED_FUNCTIONS.forEach { fn ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            AppFunctionsBridge.parseDeepLink(fn.deepLinkUri)?.let { cmd ->
                                                onRunAppFunction(cmd)
                                                statusBanner = "Executed AppFunction: ${fn.title}"
                                            }
                                        }
                                        .padding(vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Rounded.RecordVoiceOver, null, tint = accentColor, modifier = Modifier.size(20.dp))
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(fn.title, color = LiquidColors.TextPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(fn.voiceExample, color = LiquidColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                                    }
                                    Icon(Icons.Rounded.PlayArrow, "Run", tint = accentColor)
                                }
                            }
                        }
                    }

                    item {
                        StudioCard("ANDROID 17 MEMORY & EXIT TELEMETRY", accentColor) {
                            Text(
                                "Last Process Exit: ${systemHealth.lastExitReason}",
                                color = LiquidColors.TextPrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "Heap: ${systemHealth.heapUsedMb} MB / ${systemHealth.heapMaxMb} MB · Background Trim Guard Runs: ${systemHealth.memoryTrimEvents}",
                                color = LiquidColors.TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioCard(
    title: String,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    val cardFill = if (LiquidColors.isLightMode) LiquidColors.SurfaceElevated else Color(0xFF15181F)
    val cardBorder = if (LiquidColors.isLightMode) LiquidColors.GlassBorder.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.06f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(cardFill)
            .border(0.75.dp, cardBorder, RoundedCornerShape(24.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.1.sp
            ),
            color = accentColor,
            modifier = Modifier.padding(start = 2.dp)
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(LiquidColors.GlassBorder.copy(alpha = 0.22f))
        )
        content()
    }
}
