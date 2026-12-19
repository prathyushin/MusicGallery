package com.prathyushin.musicgallery.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.JspfPlaylist
import com.prathyushin.musicgallery.data.JspfPlaylistResolver
import com.prathyushin.musicgallery.data.JspfResolutionSource
import com.prathyushin.musicgallery.data.LegalCatalogCredStore
import com.prathyushin.musicgallery.data.LegalCatalogTrack
import com.prathyushin.musicgallery.data.LinkMatchSource
import com.prathyushin.musicgallery.data.MusicLinkResolver
import com.prathyushin.musicgallery.data.OpenverseAudioClient
import com.prathyushin.musicgallery.data.RadioBrowserClient
import com.prathyushin.musicgallery.data.RadioStation
import com.prathyushin.musicgallery.data.ResolvedJspfTrack
import com.prathyushin.musicgallery.data.ResolvedMusicLink
import com.prathyushin.musicgallery.data.SonicGlobeHotspot
import com.prathyushin.musicgallery.data.WorldSoundscapeCatalog
import com.prathyushin.musicgallery.data.XenoCantoClient
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.ActiveSeason
import kotlinx.coroutines.launch
import kotlin.math.hypot

private val WorldBlackPearl = Color(0xFF04141E)
private val WorldTurquoise = Color(0xFF64DBE8)
private val WorldCobalt = Color(0xFF3781FC)
private val WorldOrange = Color(0xFFFF6D04)

@Composable
fun WorldStudioSection(
    localTracks: List<Track>,
    accentColor: Color,
    onPlayTrack: (Track) -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credStore = remember(context) { LegalCatalogCredStore(context) }

    // 1. Sonic Globe state
    var selectedHotspot by remember { mutableStateOf(WorldSoundscapeCatalog.SONIC_GLOBE_HOTSPOTS.first()) }
    var globeRadioStations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var globeFieldRecordings by remember { mutableStateOf<List<LegalCatalogTrack>>(emptyList()) }
    var loadingGlobe by remember { mutableStateOf(false) }

    // 2. World Soundscapes state
    var selectedSeason by remember { mutableStateOf(ActiveSeason.MONSOON) }
    var soundscapeTracks by remember { mutableStateOf<List<LegalCatalogTrack>>(emptyList()) }
    var loadingSoundscapes by remember { mutableStateOf(false) }

    // 3. ListenBrainz JSPF state
    var lbUsername by remember { mutableStateOf("") }
    var jspfPlaylists by remember { mutableStateOf<List<JspfPlaylist>>(emptyList()) }
    var resolvedJspfTracks by remember { mutableStateOf<List<ResolvedJspfTrack>>(emptyList()) }
    var loadingJspf by remember { mutableStateOf(false) }

    // 4. Smart Link Resolver state
    var pastedUrl by remember { mutableStateOf("") }
    var resolvedLink by remember { mutableStateOf<ResolvedMusicLink?>(null) }
    var loadingLink by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // ── CARD 1: GEO-SPATIAL SONIC GLOBE ────────────────────────────────────
        WorldCard("SONIC GLOBE · LIVE RADIO & FIELD RECORDINGS", WorldTurquoise) {
            Text(
                "Tap any city pin on the vector globe to tune into local live radio or real Creative Commons field ambience.",
                color = LiquidColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(10.dp))

            val hotspots = WorldSoundscapeCatalog.SONIC_GLOBE_HOTSPOTS
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(185.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.radialGradient(
                            colors = listOf(Color(0xFF0A2738), WorldBlackPearl)
                        )
                    )
                    .border(1.dp, WorldTurquoise.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
                    .pointerInput(hotspots) {
                        detectTapGestures { tapOffset ->
                            val w = size.width.toFloat().coerceAtLeast(1f)
                            val h = size.height.toFloat().coerceAtLeast(1f)
                            val nearest = hotspots.minByOrNull { spot ->
                                hypot(tapOffset.x - spot.xFraction * w, tapOffset.y - spot.yFraction * h)
                            }
                            if (nearest != null) {
                                selectedHotspot = nearest
                                onStatusMessage("Sonic Globe pinned to ${nearest.city}, ${nearest.country}")
                            }
                        }
                    }
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    // Latitude & longitude graticule lines
                    for (i in 1..5) {
                        val y = h * (i / 6f)
                        drawLine(Color.White.copy(alpha = 0.08f), Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    }
                    for (i in 1..9) {
                        val x = w * (i / 10f)
                        drawLine(Color.White.copy(alpha = 0.08f), Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                    }
                    // Equator highlight
                    drawLine(WorldTurquoise.copy(alpha = 0.18f), Offset(0f, h * 0.5f), Offset(w, h * 0.5f), strokeWidth = 1.5f)
                    // Outer globe ring
                    drawCircle(
                        color = WorldTurquoise.copy(alpha = 0.15f),
                        radius = minOf(w, h) * 0.44f,
                        center = Offset(w * 0.5f, h * 0.5f),
                        style = Stroke(width = 1.5f)
                    )
                    // Hotspot pins
                    hotspots.forEach { spot ->
                        val px = spot.xFraction * w
                        val py = spot.yFraction * h
                        val isSelected = spot.id == selectedHotspot.id
                        if (isSelected) {
                            drawCircle(WorldOrange.copy(alpha = 0.28f), radius = 16.dp.toPx(), center = Offset(px, py))
                            drawCircle(WorldOrange, radius = 6.dp.toPx(), center = Offset(px, py))
                        } else {
                            drawCircle(WorldTurquoise.copy(alpha = 0.25f), radius = 8.dp.toPx(), center = Offset(px, py))
                            drawCircle(WorldTurquoise, radius = 3.5.dp.toPx(), center = Offset(px, py))
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                hotspots.forEach { spot ->
                    FilterChip(
                        selected = spot.id == selectedHotspot.id,
                        onClick = { selectedHotspot = spot },
                        label = { Text(spot.city) }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "${selectedHotspot.city}, ${selectedHotspot.country} · ${selectedHotspot.vibeLabel}",
                color = LiquidColors.TextPrimary,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        loadingGlobe = true
                        globeFieldRecordings = emptyList()
                        scope.launch {
                            RadioBrowserClient.searchStations(query = selectedHotspot.radioQuery, limit = 6)
                                .onSuccess { list ->
                                    globeRadioStations = list
                                    onStatusMessage("Found ${list.size} live stations near ${selectedHotspot.city}")
                                }
                                .onFailure { onStatusMessage("Radio lookup failed: ${it.message}") }
                            loadingGlobe = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = WorldOrange)
                ) {
                    Icon(Icons.Rounded.Radio, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tune Radio")
                }
                OutlinedButton(
                    onClick = {
                        loadingGlobe = true
                        globeRadioStations = emptyList()
                        scope.launch {
                            OpenverseAudioClient.searchAudio(selectedHotspot.soundscapeQuery, pageSize = 6)
                                .onSuccess { list ->
                                    globeFieldRecordings = list.map { it.toLegalCatalogTrack() }
                                    onStatusMessage("Loaded ${list.size} CC field recordings for ${selectedHotspot.city}")
                                }
                                .onFailure { onStatusMessage("Openverse lookup failed: ${it.message}") }
                            loadingGlobe = false
                        }
                    }
                ) {
                    Icon(Icons.Rounded.Public, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Field Ambience")
                }
            }

            if (loadingGlobe) {
                Spacer(Modifier.height(10.dp))
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = WorldTurquoise)
            }

            globeRadioStations.forEach { station ->
                Spacer(Modifier.height(8.dp))
                CompactPlayableRow(
                    title = station.name,
                    subtitle = "LIVE · ${station.country.ifBlank { selectedHotspot.country }} · ${station.bitrate}kbps",
                    badgeColor = WorldOrange,
                    onClick = {
                        onPlayTrack(RadioBrowserClient.toTrack(station))
                        onStatusMessage("Streaming ${station.name}")
                    }
                )
            }
            globeFieldRecordings.forEach { rec ->
                Spacer(Modifier.height(8.dp))
                CompactPlayableRow(
                    title = rec.title,
                    subtitle = "${rec.artist} · ${rec.licenseBadge}",
                    badgeColor = WorldTurquoise,
                    onClick = {
                        onPlayTrack(rec.toTrack())
                        onStatusMessage("Streaming ${rec.title}")
                    }
                )
            }
        }

        // ── CARD 2: WEATHER-PAIRED WORLD SOUNDSCAPES ───────────────────────────
        val suggestion = remember(selectedSeason) {
            WorldSoundscapeCatalog.suggestForSeason(selectedSeason, selectedHotspot.city)
        }
        WorldCard("WORLD SOUNDSCAPES · WEATHER-PAIRED CC AUDIO", accentColor) {
            Text(
                "Stream live CC0/CC-BY nature & wildlife layers on demand instead of bloating the app with bundled loops.",
                color = LiquidColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ActiveSeason.entries.forEach { season ->
                    FilterChip(
                        selected = season == selectedSeason,
                        onClick = { selectedSeason = season },
                        label = { Text(season.name.lowercase().replaceFirstChar { it.uppercase() }) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(suggestion.title, color = LiquidColors.TextPrimary, fontWeight = FontWeight.Bold)
            Text(suggestion.subtitle, color = LiquidColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        loadingSoundscapes = true
                        scope.launch {
                            OpenverseAudioClient.searchAudio(suggestion.openverseQuery, pageSize = 6)
                                .onSuccess { list ->
                                    soundscapeTracks = list.map { it.toLegalCatalogTrack() }
                                    onStatusMessage("Loaded ${list.size} Openverse ambient layers")
                                }
                                .onFailure { onStatusMessage("Ambient fetch failed: ${it.message}") }
                            loadingSoundscapes = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                ) {
                    Icon(Icons.Rounded.WaterDrop, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Openverse Ambience")
                }
                OutlinedButton(
                    onClick = {
                        loadingSoundscapes = true
                        scope.launch {
                            XenoCantoClient.searchBirdsong(suggestion.wildlifeQuery, limit = 6)
                                .onSuccess { list ->
                                    soundscapeTracks = list
                                    onStatusMessage("Loaded ${list.size} wildlife recordings")
                                }
                                .onFailure { onStatusMessage("Wildlife lookup failed: ${it.message}") }
                            loadingSoundscapes = false
                        }
                    }
                ) {
                    Text("xeno-canto Wildlife")
                }
            }
            if (loadingSoundscapes) {
                Spacer(Modifier.height(10.dp))
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = accentColor)
            }
            soundscapeTracks.forEach { item ->
                Spacer(Modifier.height(8.dp))
                CompactPlayableRow(
                    title = item.title,
                    subtitle = "${item.artist} · ${item.licenseBadge}",
                    badgeColor = WorldTurquoise,
                    onClick = {
                        onPlayTrack(item.toTrack())
                        onStatusMessage("Playing ambient layer: ${item.title}")
                    }
                )
            }
        }

        // ── CARD 3: LISTENBRAINZ JSPF WEEKLY MIX RESOLVER ──────────────────────
        WorldCard("LISTENBRAINZ JSPF WEEKLY MIX RESOLVER", WorldCobalt) {
            Text(
                "Import your ListenBrainz Weekly Exploration / Weekly Jams JSPF playlists and resolve every track locally first, then via open catalogs.",
                color = LiquidColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = lbUsername,
                onValueChange = { lbUsername = it },
                singleLine = true,
                label = { Text("ListenBrainz Username") },
                placeholder = { Text("e.g. your_username") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    loadingJspf = true
                    resolvedJspfTracks = emptyList()
                    scope.launch {
                        val token = credStore.getListenBrainzToken()
                        JspfPlaylistResolver.fetchCreatedForPlaylists(lbUsername, token)
                            .onSuccess { list ->
                                jspfPlaylists = list
                                onStatusMessage("Found ${list.size} ListenBrainz JSPF mixes")
                            }
                            .onFailure { onStatusMessage("ListenBrainz fetch failed: ${it.message}") }
                        loadingJspf = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = WorldCobalt)
            ) {
                Icon(MusicGalleryIcons.AudioEngine, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Fetch Weekly Mixes")
            }
            if (loadingJspf) {
                Spacer(Modifier.height(10.dp))
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = WorldCobalt)
            }
            jspfPlaylists.forEach { pl ->
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable {
                            loadingJspf = true
                            scope.launch {
                                val token = credStore.getListenBrainzToken()
                                val detail = if (pl.tracks.isNotEmpty()) Result.success(pl)
                                else JspfPlaylistResolver.fetchPlaylistDetails(pl.identifier, token)
                                detail.onSuccess { full ->
                                    resolvedJspfTracks = JspfPlaylistResolver.resolvePlaylistTracks(
                                        entries = full.tracks.take(15),
                                        localTracks = localTracks,
                                        resolveOpenCatalog = true
                                    )
                                    val playableCount = resolvedJspfTracks.count { it.playableTrack != null }
                                    onStatusMessage("Resolved $playableCount/${resolvedJspfTracks.size} tracks in ${full.title}")
                                }.onFailure { onStatusMessage("Couldn't load playlist tracks: ${it.message}") }
                                loadingJspf = false
                            }
                        }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(pl.title, color = LiquidColors.TextPrimary, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Tap to resolve tracks locally & via Open Music", color = LiquidColors.TextSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                    Icon(Icons.Rounded.PlayArrow, null, tint = WorldCobalt)
                }
            }
            resolvedJspfTracks.forEach { res ->
                Spacer(Modifier.height(6.dp))
                val color = when (res.source) {
                    JspfResolutionSource.LOCAL_LIBRARY -> WorldTurquoise
                    JspfResolutionSource.OPEN_CATALOG -> WorldCobalt
                    JspfResolutionSource.UNRESOLVED -> LiquidColors.TextSecondary
                }
                CompactPlayableRow(
                    title = res.entry.title,
                    subtitle = "${res.entry.creator} · ${res.source.label}",
                    badgeColor = color,
                    playable = res.playableTrack != null,
                    onClick = {
                        res.playableTrack?.let {
                            onPlayTrack(it)
                            onStatusMessage("Playing ${it.title} (${res.source.label})")
                        }
                    }
                )
            }
        }

        // ── CARD 4: SMART "PASTE ANY MUSIC LINK" RESOLVER ──────────────────────
        WorldCard("SMART MUSIC LINK RESOLVER", WorldTurquoise) {
            Text(
                "Paste any public music URL to resolve its track metadata legally and match it to your local library or Open Music.",
                color = LiquidColors.TextSecondary,
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = pastedUrl,
                onValueChange = { pastedUrl = it },
                singleLine = true,
                label = { Text("Paste Public Music URL") },
                placeholder = { Text("https://...") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    loadingLink = true
                    resolvedLink = null
                    scope.launch {
                        MusicLinkResolver.resolveMusicUrl(pastedUrl, localTracks)
                            .onSuccess { res ->
                                resolvedLink = res
                                onStatusMessage("${res.matchSource.label}: ${res.title}")
                            }
                            .onFailure { onStatusMessage("Link resolver: ${it.message}") }
                        loadingLink = false
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = WorldTurquoise)
            ) {
                Icon(Icons.Rounded.Link, null, tint = WorldBlackPearl, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Resolve Link", color = WorldBlackPearl, fontWeight = FontWeight.Bold)
            }
            if (loadingLink) {
                Spacer(Modifier.height(10.dp))
                CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = WorldTurquoise)
            }
            resolvedLink?.let { res ->
                Spacer(Modifier.height(10.dp))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(res.title, color = LiquidColors.TextPrimary, fontWeight = FontWeight.Bold)
                    Text("${res.artist} · ${res.matchSource.label}", color = WorldTurquoise, style = MaterialTheme.typography.labelSmall)
                    Text(res.attribution, color = LiquidColors.TextSecondary, style = MaterialTheme.typography.bodySmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        res.playableTrack?.let { playable ->
                            Button(
                                onClick = { onPlayTrack(playable) },
                                colors = ButtonDefaults.buttonColors(containerColor = accentColor)
                            ) {
                                Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Play in Music Gallery")
                            }
                        }
                        if (res.fallbackOpenUrl.isNotBlank() && res.matchSource == LinkMatchSource.EXTERNAL_ONLY) {
                            OutlinedButton(
                                onClick = {
                                    if (InputSanitizer.isSafePublicHttpsUrl(res.fallbackOpenUrl)) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.fallbackOpenUrl)))
                                        }
                                    }
                                }
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Open Original Link")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactPlayableRow(
    title: String,
    subtitle: String,
    badgeColor: Color,
    playable: Boolean = true,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .clickable(enabled = playable, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = LiquidColors.TextPrimary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = badgeColor, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (playable) {
            Icon(Icons.Rounded.PlayArrow, "Play", tint = badgeColor, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun WorldCard(
    title: String,
    accentColor: Color,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(22.dp))
            .padding(16.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp),
            color = accentColor,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(10.dp))
        content()
    }
}
