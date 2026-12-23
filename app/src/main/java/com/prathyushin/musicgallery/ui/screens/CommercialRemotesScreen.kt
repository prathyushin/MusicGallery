package com.prathyushin.musicgallery.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebViewClient
import com.prathyushin.musicgallery.data.InputSanitizer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.core.content.ContextCompat
import com.prathyushin.musicgallery.ui.motion.elasticOverscroll
import com.prathyushin.musicgallery.data.CommercialRemotesStore
import com.prathyushin.musicgallery.data.ListenBrainzOfficialClient
import com.prathyushin.musicgallery.data.OfficialOAuthStore
import com.prathyushin.musicgallery.data.SpotifyNowPlayingState
import com.prathyushin.musicgallery.data.SpotifyOfficialClient
import com.prathyushin.musicgallery.data.DesktopLanRemoteClient
import com.prathyushin.musicgallery.data.WebVideoCompanionHelper
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.CalmSurfaceCard
import kotlinx.coroutines.launch

private enum class CommercialRemoteTab(val label: String) {
    OFFICIAL_OAUTH("Official OAuth"),
    SOLOIST_LAN("Desktop LAN"),
    YOUTUBE_COMPANION("Web Video")
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun CommercialRemotesSettingsPage(
    accentColor: Color,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { CommercialRemotesStore(context) }
    val scope = rememberCoroutineScope()
    val labelAccent = LiquidColors.readableAccent(accentColor)
    val onAccentColor = LiquidColors.contentOnAccent(accentColor)

    var selectedTab by rememberSaveable { mutableStateOf(CommercialRemoteTab.OFFICIAL_OAUTH) }
    val oauthStore = remember(context) { OfficialOAuthStore(context) }
    var spotifyClientId by rememberSaveable { mutableStateOf(oauthStore.getSpotifyClientId()) }
    var spotifyToken by rememberSaveable { mutableStateOf(oauthStore.getSpotifyAccessToken()) }
    var spotifyNowPlaying by remember { mutableStateOf<SpotifyNowPlayingState?>(null) }
    var lbUsername by rememberSaveable { mutableStateOf(oauthStore.getListenBrainzUsername()) }
    var syncedArtists by remember { mutableStateOf(oauthStore.getSyncedTasteArtists()) }
    var oauthStatus by remember { mutableStateOf<String?>(null) }

    val initialSoloist = remember { store.loadSoloistConfig() }
    var soloistHost by rememberSaveable { mutableStateOf(initialSoloist.hostUrl) }
    var soloistKey by rememberSaveable { mutableStateOf(initialSoloist.apiKey) }
    var soloistStatus by remember { mutableStateOf<String?>(null) }

    var ytUrlInput by rememberSaveable { mutableStateOf("") }
    var activeVideoId by rememberSaveable { mutableStateOf<String?>(null) }
    var ytWebView by remember { mutableStateOf<WebView?>(null) }
    var showAndroidAutoGuide by remember { mutableStateOf(false) }
    val isPlayInstall = remember(context) { isPlayStoreInstall(context) }
    val hasCarAudioPerm = remember(context) { hasLocalAudioPermission(context) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, ytWebView) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) {
                ytWebView?.let { wv ->
                    wv.evaluateJavascript(
                        "document.getElementById('mgYtPlayer')?.contentWindow?.postMessage('{\"event\":\"command\",\"func\":\"pauseVideo\",\"args\":[]}', '*');",
                        null
                    )
                    wv.onPause()
                }
            } else if (event == Lifecycle.Event.ON_START) {
                ytWebView?.onResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            ytWebView?.destroy()
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .elasticOverscroll()
            .statusBarsPadding()
            .navigationBarsPadding(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                Column {
                    Text(
                        text = "Desktop & Web Companion",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = "Quarantined, opt-in LAN remote & foreground watch companion",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CommercialRemoteTab.entries.forEach { tab ->
                    val selected = tab == selectedTab
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .background(if (selected) accentColor else LiquidColors.GlassDarkFill)
                            .border(
                                1.dp,
                                if (selected) Color.Transparent else LiquidColors.GlassBorder,
                                RoundedCornerShape(16.dp)
                            )
                            .clickable { selectedTab = tab }
                            .padding(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = if (selected) onAccentColor else LiquidColors.TextPrimary
                        )
                    }
                }
            }
        }

        if (selectedTab == CommercialRemoteTab.OFFICIAL_OAUTH) {
            item {
                CalmSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.VerifiedUser, null, tint = labelAccent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Spotify Official OAuth & Connect",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                        }
                        Text(
                            text = "Uses official Spotify Web API v1 & PKCE OAuth. Control your active Spotify Connect devices and import your top artists into Music Gallery's recommendation algorithm.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                        OutlinedTextField(
                            value = spotifyClientId,
                            onValueChange = { spotifyClientId = it },
                            label = { Text("Spotify App Client ID (for PKCE OAuth)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = spotifyToken,
                            onValueChange = { spotifyToken = it },
                            label = { Text("Spotify OAuth Access Token (Bearer)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(accentColor)
                                    .clickable {
                                        oauthStore.saveSpotifyClientId(spotifyClientId)
                                        oauthStore.saveSpotifyAccessToken(spotifyToken)
                                        oauthStatus = "Saved Spotify OAuth credentials."
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text("Save", color = onAccentColor, fontWeight = FontWeight.Bold)
                            }
                            if (spotifyClientId.isNotBlank()) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(LiquidColors.GlassDarkFill)
                                        .clickable {
                                            oauthStore.saveSpotifyClientId(spotifyClientId)
                                            val verifier = SpotifyOfficialClient.generatePkceVerifier()
                                            oauthStore.saveSpotifyPkceVerifier(verifier)
                                            val challenge = SpotifyOfficialClient.computePkceChallengeS256(verifier)
                                            val authUrl = SpotifyOfficialClient.buildAuthorizeUrl(spotifyClientId, challenge)
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(authUrl)))
                                            }.onFailure {
                                                oauthStatus = "Could not open browser for Spotify OAuth."
                                            }
                                        }
                                        .padding(horizontal = 14.dp, vertical = 9.dp)
                                ) {
                                    Text("Launch PKCE", color = LiquidColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                                }
                            }
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(LiquidColors.GlassDarkFill)
                                    .clickable {
                                        oauthStore.saveSpotifyAccessToken(spotifyToken)
                                        scope.launch {
                                            oauthStatus = "Syncing Spotify top artists…"
                                            SpotifyOfficialClient.fetchTopArtists(spotifyToken).onSuccess { list ->
                                                val merged = (list + oauthStore.getSyncedTasteArtists()).distinct()
                                                oauthStore.saveSyncedTasteArtists(merged)
                                                syncedArtists = merged
                                                oauthStatus = "Synced ${list.size} Spotify artists into recommendation engine."
                                            }.onFailure { err ->
                                                oauthStatus = err.message ?: "Spotify sync failed"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                            ) {
                                Text("Sync Taste", color = labelAccent, fontWeight = FontWeight.Bold)
                            }
                        }

                        // Spotify Connect official remote bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(onClick = {
                                scope.launch {
                                    SpotifyOfficialClient.sendConnectCommand(spotifyToken, "previous")
                                        .onSuccess { oauthStatus = it }
                                        .onFailure { oauthStatus = it.message }
                                }
                            }) {
                                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = LiquidColors.TextPrimary)
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    SpotifyOfficialClient.sendConnectCommand(spotifyToken, "play")
                                        .onSuccess { oauthStatus = it }
                                        .onFailure { oauthStatus = it.message }
                                }
                            }) {
                                Icon(Icons.Rounded.PlayArrow, "Play", tint = accentColor)
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    SpotifyOfficialClient.sendConnectCommand(spotifyToken, "pause")
                                        .onSuccess { oauthStatus = it }
                                        .onFailure { oauthStatus = it.message }
                                }
                            }) {
                                Icon(Icons.Rounded.Pause, "Pause", tint = LiquidColors.TextPrimary)
                            }
                            IconButton(onClick = {
                                scope.launch {
                                    SpotifyOfficialClient.sendConnectCommand(spotifyToken, "next")
                                        .onSuccess { oauthStatus = it }
                                        .onFailure { oauthStatus = it.message }
                                }
                            }) {
                                Icon(Icons.Rounded.SkipNext, "Next", tint = LiquidColors.TextPrimary)
                            }
                            Spacer(Modifier.weight(1f))
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(LiquidColors.GlassDarkFill)
                                    .clickable {
                                        scope.launch {
                                            SpotifyOfficialClient.getCurrentlyPlaying(spotifyToken).onSuccess { state ->
                                                spotifyNowPlaying = state
                                                oauthStatus = if (state == null) "No active Spotify Connect session" else "${state.title} · ${state.deviceName}"
                                            }.onFailure { oauthStatus = it.message }
                                        }
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp)
                            ) {
                                Text("Refresh Player", style = MaterialTheme.typography.labelSmall, color = labelAccent)
                            }
                        }

                        spotifyNowPlaying?.let { np ->
                            Text(
                                text = "Spotify Connect (${np.deviceName}): ${np.title} — ${np.artist}",
                                style = MaterialTheme.typography.labelMedium,
                                color = labelAccent
                            )
                        }
                    }
                }
            }

            item {
                CalmSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Sync, null, tint = labelAccent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "ListenBrainz Official Taste Sync",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                        }
                        Text(
                            text = "Pull your official open-source ListenBrainz recommendations into Music Gallery's adaptive endless queue algorithm.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                        OutlinedTextField(
                            value = lbUsername,
                            onValueChange = { lbUsername = it },
                            label = { Text("ListenBrainz Username") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(accentColor)
                                .clickable {
                                    oauthStore.saveListenBrainzUsername(lbUsername)
                                    scope.launch {
                                        oauthStatus = "Fetching ListenBrainz recommendations…"
                                        ListenBrainzOfficialClient.fetchRecommendedArtists(lbUsername).onSuccess { list ->
                                            val merged = (list + oauthStore.getSyncedTasteArtists()).distinct()
                                            oauthStore.saveSyncedTasteArtists(merged)
                                            syncedArtists = merged
                                            oauthStatus = "Imported ${list.size} ListenBrainz artists into algorithm."
                                        }.onFailure { err ->
                                            oauthStatus = err.message ?: "ListenBrainz sync failed"
                                        }
                                    }
                                }
                                .padding(horizontal = 14.dp, vertical = 9.dp)
                        ) {
                            Text("Sync Recommendations", color = onAccentColor, fontWeight = FontWeight.Bold)
                        }
                        if (syncedArtists.isNotEmpty()) {
                            Text(
                                text = "Active algorithm taste profile (${syncedArtists.size}): ${syncedArtists.take(8).joinToString(", ")}",
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidColors.TextSecondary
                            )
                        }
                        oauthStatus?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelMedium, color = labelAccent)
                        }
                    }
                }
            }
        } else if (selectedTab == CommercialRemoteTab.SOLOIST_LAN) {
            item {
                CalmSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.CastConnected, null, tint = labelAccent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Music Gallery LAN Desktop Remote",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                        }
                        Text(
                            text = "Connects strictly to your own desktop LAN companion. Zero scraping; keys rotate every 90 days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                        if (initialSoloist.isTokenExpiringSoon()) {
                            Text(
                                text = "Reminder: Your Desktop LAN token is approaching the 90-day rotation window.",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color(0xFFFF6D04)
                            )
                        }
                        OutlinedTextField(
                            value = soloistHost,
                            onValueChange = { soloistHost = it },
                            label = { Text("Desktop LAN URL (e.g. http://192.168.1.25:8765)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = soloistKey,
                            onValueChange = { soloistKey = it },
                            label = { Text("Desktop LAN API Key (stored encrypted)") },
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
                                        store.saveSoloistConfig(soloistHost, soloistKey)
                                        soloistStatus = "Saved encrypted Desktop LAN credentials"
                                    }
                                    .padding(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Text("Save", color = onAccentColor, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            listOf(
                                DesktopLanRemoteClient.TransportCommand.PREVIOUS to Icons.Rounded.SkipPrevious,
                                DesktopLanRemoteClient.TransportCommand.PLAY_PAUSE to Icons.Rounded.PlayArrow,
                                DesktopLanRemoteClient.TransportCommand.NEXT to Icons.Rounded.SkipNext
                            ).forEach { (cmd, icon) ->
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            val cfg = store.loadSoloistConfig()
                                            soloistStatus = DesktopLanRemoteClient.sendCommand(cfg, cmd)
                                                .fold(onSuccess = { it }, onFailure = { it.message ?: "LAN error" })
                                        }
                                    },
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(CircleShape)
                                        .background(LiquidColors.GlassDarkFill)
                                ) {
                                    Icon(icon, cmd.label, tint = LiquidColors.TextPrimary)
                                }
                            }
                        }
                        soloistStatus?.let {
                            Text(
                                text = it,
                                style = MaterialTheme.typography.bodySmall,
                                color = labelAccent
                            )
                        }
                    }
                }
            }
        } else {
            item {
                CalmSurfaceCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.SmartDisplay, null, tint = labelAccent)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = "Music Gallery Web Video Companion",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = LiquidColors.TextPrimary
                            )
                        }
                        Text(
                            text = "Plays foreground-only embedded web video and automatically pauses when you leave the screen.",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                        OutlinedTextField(
                            value = ytUrlInput,
                            onValueChange = { ytUrlInput = it },
                            label = { Text("Paste Video URL or 11-char Video ID") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(accentColor)
                                .clickable {
                                    activeVideoId = WebVideoCompanionHelper.extractVideoId(ytUrlInput)
                                }
                                .padding(horizontal = 16.dp, vertical = 10.dp)
                        ) {
                            Text("Load in Companion", color = onAccentColor, fontWeight = FontWeight.SemiBold)
                        }
                        activeVideoId?.let { vid ->
                            AndroidView(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(16f / 9f)
                                    .clip(RoundedCornerShape(16.dp)),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.allowFileAccess = false
                                        settings.allowContentAccess = false
                                        settings.safeBrowsingEnabled = true
                                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                        settings.mediaPlaybackRequiresUserGesture = false
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?
                                            ): Boolean {
                                                val target = request?.url?.toString().orEmpty()
                                                return !InputSanitizer.isAllowedWebEmbedUrl(target)
                                            }
                                        }
                                        ytWebView = this
                                        loadDataWithBaseURL(
                                            WebVideoCompanionHelper.EMBED_BASE_URL,
                                            WebVideoCompanionHelper.buildIFrameHtml(vid),
                                            "text/html",
                                            "utf-8",
                                            null
                                        )
                                    }
                                },
                                update = { wv ->
                                    ytWebView = wv
                                    wv.loadDataWithBaseURL(
                                        WebVideoCompanionHelper.EMBED_BASE_URL,
                                        WebVideoCompanionHelper.buildIFrameHtml(vid),
                                        "text/html",
                                        "utf-8",
                                        null
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }

        // Quiet opt-in Android Auto card tucked here so non-car users aren't cluttered on main Settings
        item {
            CalmSurfaceCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showAndroidAutoGuide = true },
                shape = RoundedCornerShape(22.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DirectionsCar,
                        contentDescription = null,
                        tint = labelAccent,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "Android Auto (Car)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = if (isPlayInstall) {
                                "Ready for USB & Wireless · Music, Radio & Podcasts"
                            } else {
                                "APK install · Tap for 1-time car setup steps"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(LiquidColors.GlassDarkFill)
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = "Setup",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = labelAccent
                        )
                    }
                }
            }
        }
    }

    if (showAndroidAutoGuide) {
        AndroidAutoSetupDialog(
            isPlayInstall = isPlayInstall,
            hasAudioPermission = hasCarAudioPerm,
            onOpenAndroidAutoSettings = {
                val launchIntent = context.packageManager
                    .getLaunchIntentForPackage("com.google.android.projection.gearhead")
                val target = launchIntent ?: Intent(Settings.ACTION_SETTINGS)
                target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(target) }
            },
            onDismiss = { showAndroidAutoGuide = false }
        )
    }
}

private fun isPlayStoreInstall(context: Context): Boolean {
    return runCatching {
        val installer = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getInstallerPackageName(context.packageName)
        }
        installer == "com.android.vending"
    }.getOrDefault(false)
}

private fun hasLocalAudioPermission(context: Context): Boolean {
    val perm = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }
    return ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
}

@Composable
private fun AndroidAutoSetupDialog(
    isPlayInstall: Boolean,
    hasAudioPermission: Boolean,
    onOpenAndroidAutoSettings: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = "Android Auto Setup",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isPlayInstall) {
                        "Installed from Google Play — just plug in USB or connect wirelessly and Music Gallery appears automatically in your car."
                    } else {
                        "Because this build was installed from an APK (not Google Play), Android Auto hides it until you turn on Unknown sources once:"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = LiquidColors.TextSecondary
                )
                if (!isPlayInstall) {
                    Text(
                        text = "1. Open Android Auto settings on your phone.\n" +
                            "2. Scroll to Version and tap it 10 times to enable Developer mode.\n" +
                            "3. Tap the 3-dot menu → Developer settings → turn on Unknown sources.\n" +
                            "4. Reconnect USB or wireless Android Auto.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextPrimary
                    )
                }
                Text(
                    text = "Local Music Permission: " + if (hasAudioPermission) {
                        "Granted (Library ready)"
                    } else {
                        "Not granted (grant once so local songs appear; Radio & Podcasts still work online)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasAudioPermission) Color(0xFF10B981) else Color(0xFFF59E0B)
                )
                Text(
                    text = "Includes Music, Live Radio, Podcasts (-15s / +30s / speed), and hands-free Google Assistant voice search.",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextMuted
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onOpenAndroidAutoSettings()
                onDismiss()
            }) {
                Text("Open Auto Settings")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}
