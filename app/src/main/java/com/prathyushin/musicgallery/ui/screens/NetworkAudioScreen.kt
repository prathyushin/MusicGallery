package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Hub
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.FederatedPodClient
import com.prathyushin.musicgallery.data.LegalCatalogCredStore
import com.prathyushin.musicgallery.data.MusicBrainzClient
import com.prathyushin.musicgallery.data.NetworkAudioStore
import com.prathyushin.musicgallery.data.ScrobbleQueueEngine
import com.prathyushin.musicgallery.data.RadioBrowserClient
import com.prathyushin.musicgallery.data.RadioGenre
import com.prathyushin.musicgallery.data.RadioStation
import com.prathyushin.musicgallery.data.SelfHostedMusicClient
import com.prathyushin.musicgallery.data.SelfHostedOfflineCache
import com.prathyushin.musicgallery.data.SelfHostedServerConfig
import com.prathyushin.musicgallery.data.ServerProtocol
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import kotlinx.coroutines.launch
import java.util.Locale

private enum class NetworkAudioTab(val label: String) {
    INTERNET_RADIO("Radio"),
    SELF_HOSTED("Servers"),
    PODS_AND_KEYS("Pods & Keys")
}

@Composable
fun NetworkAudioSettingsPage(
    accentColor: Color,
    onPlayTracks: (List<Track>, Int) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { NetworkAudioStore(context) }
    val credStore = remember(context) { LegalCatalogCredStore(context) }
    val scope = rememberCoroutineScope()
    val labelAccent = LiquidColors.readableAccent(accentColor)
    val onAccentColor = LiquidColors.contentOnAccent(accentColor)

    var selectedTab by rememberSaveable { mutableStateOf(NetworkAudioTab.INTERNET_RADIO) }

    // Internet Radio state
    var selectedGenre by rememberSaveable { mutableStateOf(RadioGenre.LOFI) }
    var radioQuery by rememberSaveable { mutableStateOf("") }
    var radioStations by remember { mutableStateOf<List<RadioStation>>(emptyList()) }
    var favoriteStations by remember { mutableStateOf(store.loadFavoriteStations()) }
    var radioLoading by remember { mutableStateOf(false) }
    var jamendoClientId by rememberSaveable { mutableStateOf(credStore.getJamendoClientId()) }
    var piKey by rememberSaveable { mutableStateOf(credStore.getPodcastIndexKey()) }
    var piSecret by rememberSaveable { mutableStateOf(credStore.getPodcastIndexSecret()) }
    var lbToken by rememberSaveable { mutableStateOf(credStore.getListenBrainzToken()) }
    var podUrl by rememberSaveable { mutableStateOf("") }
    var podStatus by remember { mutableStateOf<String?>(null) }
    var podTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var keysStatus by remember { mutableStateOf<String?>(null) }
    var radioError by remember { mutableStateOf<String?>(null) }

    // Self-Hosted Server state
    var serverConfig by remember { mutableStateOf(store.loadServerConfig()) }
    var serverProtocol by remember { mutableStateOf(serverConfig.protocol) }
    var serverUrlInput by remember { mutableStateOf(serverConfig.serverUrl) }
    var serverUserInput by remember { mutableStateOf(serverConfig.username) }
    var serverPassInput by remember { mutableStateOf(serverConfig.password) }
    var serverStatus by remember { mutableStateOf<String?>(null) }
    var serverLoading by remember { mutableStateOf(false) }
    var serverSearchQuery by rememberSaveable { mutableStateOf("") }
    var serverTracks by remember { mutableStateOf<List<Track>>(emptyList()) }
    var cachedTracks by remember { mutableStateOf(SelfHostedOfflineCache.loadCachedTracks(context)) }
    var cachedSizeBytes by remember { mutableStateOf(SelfHostedOfflineCache.cacheSizeBytes(context)) }
    var cachingTrackIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var showServerForm by remember { mutableStateOf(!serverConfig.isConfigured) }

    fun refreshOfflineCacheState() {
        cachedTracks = SelfHostedOfflineCache.loadCachedTracks(context)
        cachedSizeBytes = SelfHostedOfflineCache.cacheSizeBytes(context)
    }

    fun loadRadio(genre: RadioGenre = selectedGenre, query: String = radioQuery) {
        scope.launch {
            radioLoading = true
            radioError = null
            RadioBrowserClient.searchStations(genre = genre, query = query)
                .onSuccess { radioStations = it }
                .onFailure { radioError = "Couldn't reach Radio Browser (${it.message ?: "offline"})." }
            radioLoading = false
        }
    }

    fun loadServerTracks(config: SelfHostedServerConfig = serverConfig, query: String = serverSearchQuery) {
        if (!config.isConfigured) return
        scope.launch {
            serverLoading = true
            serverStatus = null
            SelfHostedMusicClient.fetchTracks(config, query = query)
                .onSuccess { list ->
                    serverTracks = list
                    serverStatus = if (list.isEmpty()) "Connected · No matching audio tracks found." else "Connected · ${list.size} tracks loaded"
                }
                .onFailure { err ->
                    serverStatus = "Connection error: ${err.message ?: "Check server URL & credentials"}"
                }
            serverLoading = false
        }
    }

    LaunchedEffect(selectedTab, selectedGenre) {
        if (selectedTab == NetworkAudioTab.INTERNET_RADIO && radioStations.isEmpty() && !radioLoading) {
            loadRadio(selectedGenre, radioQuery)
        } else if (selectedTab == NetworkAudioTab.SELF_HOSTED) {
            refreshOfflineCacheState()
            if (serverConfig.isConfigured && serverTracks.isEmpty() && !serverLoading) {
                loadServerTracks(serverConfig, serverSearchQuery)
            }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 52.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = LiquidColors.TextPrimary
                    )
                }
                Spacer(Modifier.width(4.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "Network Audio & Radio",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = "Optional · Navidrome, Jellyfin, Subsonic & Live Radio",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }
        }

        // Clean 2-tab pill switcher
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                NetworkAudioTab.entries.forEach { tab ->
                    val selected = selectedTab == tab
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(CircleShape)
                            .background(if (selected) accentColor else LiquidColors.GlassDarkFill)
                            .border(1.dp, if (selected) accentColor else LiquidColors.GlassBorder, CircleShape)
                            .clickable { selectedTab = tab }
                            .padding(vertical = 11.dp, horizontal = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = when (tab) {
                                NetworkAudioTab.INTERNET_RADIO -> Icons.Rounded.Radio
                                NetworkAudioTab.SELF_HOSTED -> Icons.Rounded.Dns
                                NetworkAudioTab.PODS_AND_KEYS -> Icons.Rounded.Hub
                            },
                            contentDescription = null,
                            tint = if (selected) onAccentColor else LiquidColors.TextSecondary,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = tab.label,
                            color = if (selected) onAccentColor else LiquidColors.TextPrimary,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (selectedTab == NetworkAudioTab.PODS_AND_KEYS) {
            item {
                LiquidGlassContainer(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Optional BYOK Catalog Keys & ListenBrainz",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = "All keys are encrypted locally via Android Keystore AES-256-GCM.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                        OutlinedTextField(
                            value = jamendoClientId,
                            onValueChange = { jamendoClientId = it },
                            label = { Text("Jamendo v3 Client ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = piKey,
                            onValueChange = { piKey = it },
                            label = { Text("Podcast Index API Key") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = piSecret,
                            onValueChange = { piSecret = it },
                            label = { Text("Podcast Index API Secret") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = lbToken,
                            onValueChange = { lbToken = it },
                            label = { Text("ListenBrainz User Token") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accentColor)
                                    .clickable {
                                        credStore.saveJamendoClientId(jamendoClientId)
                                        credStore.savePodcastIndexKeys(piKey, piSecret)
                                        credStore.saveListenBrainzToken(lbToken)
                                        keysStatus = "Saved encrypted catalog keys"
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text("Save Keys", color = onAccentColor, fontWeight = FontWeight.SemiBold)
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LiquidColors.GlassDarkFill)
                                    .border(1.dp, LiquidColors.GlassBorder, RoundedCornerShape(14.dp))
                                    .clickable {
                                        scope.launch {
                                            keysStatus = ScrobbleQueueEngine.syncPendingToListenBrainz(context)
                                                .fold(
                                                    onSuccess = { "Synced $it ListenBrainz scrobble(s)" },
                                                    onFailure = { it.message ?: "Sync failed" }
                                                )
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text("Sync Scrobbles (${ScrobbleQueueEngine.pendingCount()})", color = LiquidColors.TextPrimary)
                            }
                        }
                        keysStatus?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = labelAccent)
                        }
                    }
                }
            }
            item {
                LiquidGlassContainer(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Federated Pods (Funkwhale / PeerTube Audio)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary
                        )
                        OutlinedTextField(
                            value = podUrl,
                            onValueChange = { podUrl = it },
                            label = { Text("Instance URL (e.g. https://open.audio)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accentColor)
                                    .clickable {
                                        scope.launch {
                                            val isFw = FederatedPodClient.detectFunkwhalePod(podUrl)
                                            if (isFw) {
                                                podStatus = "Funkwhale pod detected — connect via Subsonic API in Servers tab"
                                            } else {
                                                FederatedPodClient.fetchPeerTubeAudioTracks(podUrl)
                                                    .onSuccess { list ->
                                                        podTracks = list.map { it.toTrack() }
                                                        podStatus = "Loaded ${list.size} PeerTube HLS audio items"
                                                    }
                                                    .onFailure { err ->
                                                        val caa = MusicBrainzClient.findCoverArtUrl("Various", podUrl)
                                                        podStatus = err.message ?: (if (caa != null) "Reachable" else "Unable to query pod")
                                                    }
                                            }
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text("Inspect / Load Pod", color = onAccentColor, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        podStatus?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall, color = labelAccent)
                        }
                    }
                }
            }
            items(podTracks, key = { "pod_${it.id}" }) { track ->
                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayTracks(podTracks, podTracks.indexOf(track).coerceAtLeast(0)) },
                    shape = RoundedCornerShape(18.dp)
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(track.title, color = LiquidColors.TextPrimary, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(track.artist, color = LiquidColors.TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                        }
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = accentColor)
                    }
                }
            }
        } else if (selectedTab == NetworkAudioTab.INTERNET_RADIO) {
            if (favoriteStations.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "SAVED STATIONS",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold),
                            color = labelAccent
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(favoriteStations, key = { "fav-radio-${it.stationUuid}" }) { st ->
                                LiquidGlassContainer(
                                    modifier = Modifier.clickable {
                                        val queue = favoriteStations.map(RadioBrowserClient::toTrack)
                                        val idx = favoriteStations.indexOfFirst { it.stationUuid == st.stationUuid }.coerceAtLeast(0)
                                        onPlayTracks(queue, idx)
                                    },
                                    shape = CircleShape
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.Radio, null, tint = labelAccent, modifier = Modifier.size(15.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = st.name,
                                            color = LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = radioQuery,
                        onValueChange = { radioQuery = it },
                        singleLine = true,
                        placeholder = { Text("Search live radio stations...", color = LiquidColors.TextMuted) },
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LiquidColors.TextPrimary,
                            unfocusedTextColor = LiquidColors.TextPrimary,
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = LiquidColors.GlassBorder
                        )
                    )
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(accentColor)
                            .clickable { loadRadio(selectedGenre, radioQuery) },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Search", tint = onAccentColor)
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(RadioGenre.entries) { genre ->
                        val active = radioQuery.isBlank() && selectedGenre == genre
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) accentColor else LiquidColors.GlassDarkFill)
                                .border(1.dp, if (active) accentColor else LiquidColors.GlassBorder, CircleShape)
                                .clickable {
                                    selectedGenre = genre
                                    radioQuery = ""
                                    loadRadio(genre, "")
                                }
                                .padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Text(
                                text = genre.label,
                                color = if (active) onAccentColor else LiquidColors.TextPrimary,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }

            if (radioLoading) {
                item {
                    Box(Modifier.fillMaxWidth().padding(vertical = 28.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                    }
                }
            } else if (radioError != null) {
                item {
                    LiquidGlassContainer(Modifier.fillMaxWidth(), shape = RoundedCornerShape(18.dp)) {
                        Text(
                            text = radioError!!,
                            color = LiquidColors.TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(radioStations, key = { it.stationUuid }) { station ->
                    val isFav = favoriteStations.any { it.stationUuid == station.stationUuid }
                    LiquidGlassContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val queue = radioStations.map(RadioBrowserClient::toTrack)
                                val idx = radioStations.indexOfFirst { it.stationUuid == station.stationUuid }.coerceAtLeast(0)
                                onPlayTracks(queue, idx)
                            },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accentColor.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.Radio, contentDescription = null, tint = labelAccent)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = station.name,
                                    color = LiquidColors.TextPrimary,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val meta = buildList {
                                    if (station.country.isNotBlank()) add(station.country)
                                    if (station.bitrate > 0) add("${station.bitrate} kbps")
                                }.joinToString(" · ").ifBlank { "Live Stream" }
                                Text(
                                    text = meta,
                                    color = LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    val updated = if (isFav) {
                                        favoriteStations.filterNot { it.stationUuid == station.stationUuid }
                                    } else {
                                        (listOf(station) + favoriteStations).distinctBy { it.stationUuid }.take(20)
                                    }
                                    favoriteStations = updated
                                    store.saveFavoriteStations(updated)
                                }
                            ) {
                                Icon(
                                    imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                    contentDescription = "Save station",
                                    tint = if (isFav) labelAccent else LiquidColors.TextSecondary
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = onAccentColor, modifier = Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        } else {
            // Self-Hosted Server tab (Navidrome / Subsonic / Jellyfin + Offline Cache)
            item {
                LiquidGlassContainer(Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = if (serverConfig.isConfigured) "${serverConfig.protocol.label} Connected" else "Connect Your Personal Server",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = LiquidColors.TextPrimary
                                )
                                Text(
                                    text = if (serverConfig.isConfigured) serverConfig.serverUrl else "Stream & cache your own Navidrome, Subsonic, or Jellyfin library.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (serverConfig.isConfigured) {
                                Text(
                                    text = if (showServerForm) "Hide" else "Edit",
                                    color = labelAccent,
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.clickable { showServerForm = !showServerForm }.padding(6.dp)
                                )
                            }
                        }

                        if (showServerForm) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ServerProtocol.entries.forEach { proto ->
                                    val selected = serverProtocol == proto
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(if (selected) accentColor else LiquidColors.GlassDarkFill)
                                            .border(1.dp, if (selected) accentColor else LiquidColors.GlassBorder, CircleShape)
                                            .clickable { serverProtocol = proto }
                                            .padding(vertical = 9.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = proto.label,
                                            color = if (selected) onAccentColor else LiquidColors.TextPrimary,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = serverUrlInput,
                                onValueChange = { serverUrlInput = it },
                                singleLine = true,
                                label = { Text("Server URL (e.g. https://music.example.com)") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = LiquidColors.TextPrimary,
                                    unfocusedTextColor = LiquidColors.TextPrimary,
                                    focusedBorderColor = accentColor,
                                    unfocusedBorderColor = LiquidColors.GlassBorder
                                )
                            )
                            OutlinedTextField(
                                value = serverUserInput,
                                onValueChange = { serverUserInput = it },
                                singleLine = true,
                                label = { Text("Username") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = LiquidColors.TextPrimary,
                                    unfocusedTextColor = LiquidColors.TextPrimary,
                                    focusedBorderColor = accentColor,
                                    unfocusedBorderColor = LiquidColors.GlassBorder
                                )
                            )
                            OutlinedTextField(
                                value = serverPassInput,
                                onValueChange = { serverPassInput = it },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation(),
                                label = { Text("Password") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedTextColor = LiquidColors.TextPrimary,
                                    unfocusedTextColor = LiquidColors.TextPrimary,
                                    focusedBorderColor = accentColor,
                                    unfocusedBorderColor = LiquidColors.GlassBorder
                                )
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(CircleShape)
                                        .background(accentColor)
                                        .clickable {
                                            val candidate = SelfHostedServerConfig(
                                                protocol = serverProtocol,
                                                serverUrl = serverUrlInput,
                                                username = serverUserInput,
                                                password = serverPassInput
                                            )
                                            scope.launch {
                                                serverLoading = true
                                                serverStatus = "Testing connection..."
                                                SelfHostedMusicClient.testAndConnect(candidate)
                                                    .onSuccess { verified ->
                                                        serverConfig = verified
                                                        store.saveServerConfig(verified)
                                                        showServerForm = false
                                                        loadServerTracks(verified, "")
                                                    }
                                                    .onFailure { err ->
                                                        serverStatus = "Couldn't connect: ${err.message ?: "Check URL & credentials"}"
                                                        serverLoading = false
                                                    }
                                            }
                                        }
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Connect & Test", color = onAccentColor, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
                                }

                                if (serverConfig.isConfigured) {
                                    Box(
                                        modifier = Modifier
                                            .clip(CircleShape)
                                            .background(LiquidColors.GlassBorder)
                                            .clickable {
                                                store.clearServerConfig()
                                                serverConfig = SelfHostedServerConfig()
                                                serverUrlInput = ""
                                                serverUserInput = ""
                                                serverPassInput = ""
                                                serverTracks = emptyList()
                                                serverStatus = "Disconnected."
                                                showServerForm = true
                                            }
                                            .padding(horizontal = 16.dp, vertical = 12.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Disconnect", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }

                        if (!serverStatus.isNullOrBlank()) {
                            Text(
                                text = serverStatus!!,
                                color = labelAccent,
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                }
            }

            // Offline Cached Self-Hosted Tracks (works even with no internet connection)
            if (cachedTracks.isNotEmpty()) {
                item {
                    val mb = String.format(Locale.US, "%.1f MB", cachedSizeBytes / (1024.0 * 1024.0))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "OFFLINE CACHED (${cachedTracks.size} · $mb)",
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold),
                            color = labelAccent
                        )
                        Text(
                            text = "Play All",
                            color = labelAccent,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            modifier = Modifier.clickable { onPlayTracks(cachedTracks, 0) }.padding(4.dp)
                        )
                    }
                }
                items(cachedTracks, key = { "cached-${it.id}" }) { track ->
                    LiquidGlassContainer(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val idx = cachedTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                onPlayTracks(cachedTracks, idx)
                            },
                        shape = RoundedCornerShape(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TrackArtwork(track = track, size = 44.dp, cornerRadius = 11.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = track.title,
                                    color = LiquidColors.TextPrimary,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${track.artist} · Offline ready",
                                    color = labelAccent,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    SelfHostedOfflineCache.removeCachedTrack(context, track.id)
                                    refreshOfflineCacheState()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove from offline cache",
                                    tint = LiquidColors.TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (serverConfig.isConfigured) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = serverSearchQuery,
                            onValueChange = { serverSearchQuery = it },
                            singleLine = true,
                            placeholder = { Text("Search your server library...", color = LiquidColors.TextMuted) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LiquidColors.TextPrimary,
                                unfocusedTextColor = LiquidColors.TextPrimary,
                                focusedBorderColor = accentColor,
                                unfocusedBorderColor = LiquidColors.GlassBorder
                            )
                        )
                        Box(
                            modifier = Modifier
                                .size(52.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(accentColor)
                                .clickable { loadServerTracks(serverConfig, serverSearchQuery) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search server", tint = onAccentColor)
                        }
                    }
                }

                if (serverLoading) {
                    item {
                        Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                        }
                    }
                } else {
                    items(serverTracks, key = { "srv-${it.id}" }) { track ->
                        val isCached = cachedTracks.any { it.id == track.id }
                        val isCaching = track.id in cachingTrackIds
                        LiquidGlassContainer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val resolvedQueue = serverTracks.map { SelfHostedOfflineCache.cachedTrackOrOriginal(context, it) }
                                    val idx = serverTracks.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
                                    onPlayTracks(resolvedQueue, idx)
                                },
                            shape = RoundedCornerShape(18.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TrackArtwork(track = track, size = 48.dp, cornerRadius = 12.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isCached) "${track.artist} · Cached offline" else "${track.artist} · ${track.album}",
                                        color = if (isCached) labelAccent else LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (isCaching) {
                                    CircularProgressIndicator(
                                        color = accentColor,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(24.dp).padding(2.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                } else {
                                    IconButton(
                                        onClick = {
                                            if (isCached) {
                                                SelfHostedOfflineCache.removeCachedTrack(context, track.id)
                                                refreshOfflineCacheState()
                                            } else {
                                                scope.launch {
                                                    cachingTrackIds = cachingTrackIds + track.id
                                                    SelfHostedOfflineCache.cacheTrackOffline(context, track)
                                                        .onSuccess {
                                                            refreshOfflineCacheState()
                                                            serverStatus = "Cached '${track.title}' for offline playback"
                                                        }
                                                        .onFailure { err ->
                                                            serverStatus = "Cache failed: ${err.message ?: "offline"}"
                                                        }
                                                    cachingTrackIds = cachingTrackIds - track.id
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = if (isCached) Icons.Rounded.OfflinePin else Icons.Rounded.Download,
                                            contentDescription = if (isCached) "Remove offline cache" else "Cache offline",
                                            tint = if (isCached) labelAccent else LiquidColors.TextSecondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(accentColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = onAccentColor, modifier = Modifier.size(19.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
