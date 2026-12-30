package com.prathyushin.musicgallery.ui.screens

import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebView
import java.net.URLEncoder
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import kotlinx.coroutines.delay
import org.json.JSONObject
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.webshield.AdBlockFilterEngine
import com.prathyushin.musicgallery.webshield.BackgroundAudioWebView
import com.prathyushin.musicgallery.webshield.HardenedSandboxWebViewClient
import com.prathyushin.musicgallery.webshield.SandboxedSite
import com.prathyushin.musicgallery.webshield.SandboxedSiteStore
import com.prathyushin.musicgallery.webshield.ShieldSessionStats
import com.prathyushin.musicgallery.webshield.WebSandboxHardener
import com.prathyushin.musicgallery.webshield.YtClientDomBridge
import com.prathyushin.musicgallery.webshield.YtClientTrack

/**
 * Separate Liquid Glass section ("Web Portals") hosting the multi-layer ad-blocking
 * web sandbox with native touch, pinch-to-zoom, and smooth scrolling.
 */
@Composable
fun WebSandboxScreen(
    accentColor: Color = LiquidColors.Accent,
    preconfiguredSites: List<SandboxedSite> = emptyList(),
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val store = remember(context) { SandboxedSiteStore(context) }
    val filterEngine = remember { AdBlockFilterEngine() }
    val stats = remember { ShieldSessionStats() }

    var savedSites by remember { mutableStateOf(store.loadSites()) }
    var globalShieldEnabled by remember { mutableStateOf(store.isGlobalShieldEnabled()) }
    var activeSite by remember { mutableStateOf<SandboxedSite?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val allSites = remember(preconfiguredSites, savedSites) {
        val seenUrls = HashSet<String>()
        (preconfiguredSites + savedSites).filter { seenUrls.add(it.url.lowercase()) }
    }

    if (activeSite != null) {
        SandboxedWebPortalView(
            site = activeSite!!,
            accentColor = accentColor,
            filterEngine = filterEngine,
            stats = stats,
            initialShieldEnabled = globalShieldEnabled && activeSite!!.shieldEnabled,
            onBack = { activeSite = null }
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top header with 44.dp circular glass back button
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = Color(0xFF15181F),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier
                        .size(44.dp)
                        .clickable { onBack() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        text = "Web Portals",
                        style = MaterialTheme.typography.titleLarge,
                        color = LiquidColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Clean, ad-free web sandbox",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }

            Surface(
                shape = CircleShape,
                color = accentColor,
                modifier = Modifier
                    .size(44.dp)
                    .clickable { showAddDialog = true }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Add Website",
                        tint = LiquidColors.contentOnAccent(accentColor),
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }

        // Shield status grouped 24.dp Liquid Glass card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF15181F),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(accentColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (globalShieldEnabled) "Shield Active" else "Shield Paused",
                        style = MaterialTheme.typography.bodyLarge,
                        color = LiquidColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Blocks ads, pop-ups, and trackers automatically",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary
                    )
                }
                Switch(
                    checked = globalShieldEnabled,
                    onCheckedChange = { enabled ->
                        globalShieldEnabled = enabled
                        store.setGlobalShieldEnabled(enabled)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = LiquidColors.contentOnAccent(accentColor),
                        checkedTrackColor = accentColor
                    )
                )
            }
        }

        // Connected websites grouped 24.dp card
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF15181F),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            if (allSites.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.18f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Language,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            text = "No websites connected yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = LiquidColors.TextPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Tap + to connect a website and browse without ads",
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    itemsIndexed(allSites, key = { _, s -> s.id }) { idx, site ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { activeSite = site }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(accentColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = site.title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = LiquidColors.TextPrimary,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = site.subtitle.ifBlank { site.url },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (savedSites.any { it.id == site.id }) {
                                IconButton(
                                    onClick = {
                                        store.removeSite(site.id)
                                        savedSites = store.loadSites()
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove Website",
                                        tint = LiquidColors.TextSecondary
                                    )
                                }
                            }
                        }
                        if (idx < allSites.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 64.dp, end = 16.dp),
                                thickness = 0.5.dp,
                                color = Color.White.copy(alpha = 0.08f)
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddWebsiteDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { title, url ->
                val result = store.addSite(title, url)
                if (result.isSuccess) {
                    savedSites = store.loadSites()
                    showAddDialog = false
                }
                result.exceptionOrNull()?.message
            }
        )
    }
}

@Composable
private fun SandboxedWebPortalView(
    site: SandboxedSite,
    accentColor: Color,
    filterEngine: AdBlockFilterEngine,
    stats: ShieldSessionStats,
    initialShieldEnabled: Boolean,
    onBack: () -> Unit
) {
    var shieldEnabled by remember(site.id) { mutableStateOf(initialShieldEnabled) }
    var isLoading by remember(site.id) { mutableStateOf(true) }
    var blockedTotal by remember(site.id) { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    DisposableEffect(site.id) {
        stats.reset()
        onDispose {
            runCatching { webViewRef?.stopLoading() }
            runCatching { webViewRef?.destroy() }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
    ) {
        // Liquid Glass top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF15181F))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.08f),
                modifier = Modifier
                    .size(44.dp)
                    .clickable {
                        val wv = webViewRef
                        if (wv != null && wv.canGoBack()) {
                            wv.goBack()
                        } else {
                            onBack()
                        }
                    }
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = site.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (shieldEnabled) "$blockedTotal ads & trackers blocked" else "Shield paused",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (shieldEnabled) accentColor else LiquidColors.TextSecondary,
                    maxLines = 1
                )
            }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (shieldEnabled) accentColor.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.08f),
                modifier = Modifier.clickable {
                    shieldEnabled = !shieldEnabled
                    webViewRef?.reload()
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = "Toggle Shield",
                        tint = if (shieldEnabled) accentColor else LiquidColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (shieldEnabled) "On" else "Off",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
            IconButton(
                onClick = {
                    WebSandboxHardener.wipeSandboxSession(webViewRef)
                    stats.reset()
                    blockedTotal = 0
                    webViewRef?.loadUrl(site.url)
                }
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Reload Clean",
                    tint = Color.White
                )
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = accentColor,
                trackColor = Color.Transparent
            )
        }

        // Hardened WebView with native touch, pinch-zoom & smooth scroll
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                BackgroundAudioWebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    WebSandboxHardener.applySandboxSettings(this)
                    webViewClient = HardenedSandboxWebViewClient(
                        filterEngine = filterEngine,
                        stats = stats,
                        isShieldEnabled = { shieldEnabled },
                        customSelectorsProvider = { site.customCosmeticSelectors },
                        onStatsChanged = { blockedTotal = stats.totalBlocked() },
                        onLoadingChanged = { loading -> isLoading = loading }
                    )
                    webViewRef = this
                    loadUrl(site.url)
                }
            }
        )
    }
}

@Composable
private fun AddWebsiteDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String) -> String?
) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect Website") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; errorMsg = null },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it; errorMsg = null },
                    label = { Text("Website address") },
                    placeholder = { Text("https://example.com") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val err = onAdd(title, url)
                    if (err != null) errorMsg = err
                }
            ) {
                Text("Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

/**
 * Dedicated Liquid Glass YT Client sandbox embedded inside the Explore ("Streaming World") tab.
 *
 * Uses the multi-layer Brave Shields-style blocker (network interception, cosmetic ad hiding,
 * tracker stripping, and isolated WebView settings) while preserving full native touch,
 * pinch-to-zoom, and smooth scrolling.
 */
@Composable
fun YtClientSandboxView(
    accentColor: Color = LiquidColors.Accent,
    searchQuery: String = "",
    initialUrl: String? = null,
    likedVideoIds: Set<String> = emptySet(),
    onPlaybackTelemetry: ((videoId: String, title: String, artist: String, artworkUrl: String, isPlaying: Boolean, currentSec: Double, durationSec: Double) -> Unit)? = null,
    onCatalogDiscovered: ((List<YtClientTrack>) -> Unit)? = null,
    onLikeCurrentTrack: ((videoId: String, title: String, artist: String, artworkUrl: String, durationMs: Long) -> Unit)? = null,
    onWebViewReady: ((WebView?) -> Unit)? = null,
    onExit: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val filterEngine = remember { AdBlockFilterEngine() }
    val stats = remember { ShieldSessionStats() }
    var useMusicMode by remember { mutableStateOf(true) }
    var shieldEnabled by remember { mutableStateOf(true) }
    var isLoading by remember { mutableStateOf(true) }
    var blockedTotal by remember { mutableIntStateOf(0) }
    var showShieldSheet by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    var activeVideoId by remember { mutableStateOf("") }
    var activeTitle by remember { mutableStateOf("") }
    var activeArtist by remember { mutableStateOf("") }
    var activeArtwork by remember { mutableStateOf("") }
    var activeDurationMs by remember { mutableStateOf(180_000L) }

    val cleanQuery = searchQuery.trim()
    val cleanInitial = initialUrl?.trim().orEmpty()
    val targetUrl = remember(useMusicMode, cleanQuery, cleanInitial) {
        when {
            cleanInitial.startsWith("https://") -> cleanInitial
            cleanQuery.isNotEmpty() -> {
                val enc = URLEncoder.encode(cleanQuery, "UTF-8")
                if (useMusicMode) "https://music.youtube.com/search?q=$enc"
                else "https://m.youtube.com/results?search_query=$enc"
            }
            else -> if (useMusicMode) "https://music.youtube.com" else "https://m.youtube.com"
        }
    }

    LaunchedEffect(targetUrl) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (wv.url != targetUrl) {
            wv.loadUrl(targetUrl)
        }
    }

    // Read-only playback telemetry & catalog discovery observer
    LaunchedEffect(webViewRef, onPlaybackTelemetry, onCatalogDiscovered, onLikeCurrentTrack) {
        val probeJs = YtClientDomBridge.buildSandboxProbeJs()
        val catalogJs = YtClientDomBridge.buildCatalogExtractorJs()
        var tickCount = 0
        while (true) {
            delay(1000L)
            val wv = webViewRef ?: continue
            tickCount++
            wv.evaluateJavascript(probeJs) { raw ->
                if (raw.isNullOrBlank() || raw == "null" || raw == "\"\"") return@evaluateJavascript
                runCatching {
                    val unquoted = if (raw.startsWith("\"") && raw.endsWith("\"")) {
                        org.json.JSONTokener(raw).nextValue()?.toString().orEmpty()
                    } else raw
                    if (unquoted.isBlank()) return@runCatching
                    val obj = JSONObject(unquoted)
                    val vid = obj.optString("videoId").trim()
                    val title = obj.optString("title").trim()
                    val artist = obj.optString("artist").trim()
                    val artwork = obj.optString("artwork").trim()
                    val isPlaying = obj.optBoolean("isPlaying", false)
                    val curSec = obj.optDouble("currentSec", 0.0)
                    val durSec = obj.optDouble("durationSec", 0.0)
                    if (vid.isNotBlank()) {
                        if (vid != activeVideoId) {
                            activeVideoId = vid
                            activeTitle = ""
                            activeArtist = ""
                            activeArtwork = ""
                            activeDurationMs = 180_000L
                        }
                        if (!YtClientDomBridge.isGenericPlaceholderTitle(title)) {
                            activeTitle = title
                        }
                        if (!YtClientDomBridge.isGenericPlaceholderTitle(artist)) {
                            activeArtist = artist
                        }
                        if (artwork.isNotBlank()) {
                            activeArtwork = artwork
                        }
                        if (durSec > 10.0) activeDurationMs = (durSec * 1000.0).toLong()
                        onPlaybackTelemetry?.invoke(
                            vid,
                            activeTitle.ifBlank { "YouTube Track" },
                            activeArtist.ifBlank { "YouTube Music" },
                            activeArtwork,
                            isPlaying,
                            curSec,
                            durSec
                        )
                    }
                }
            }
            if (onCatalogDiscovered != null && (tickCount == 2 || tickCount % 5 == 0)) {
                wv.evaluateJavascript(catalogJs) { raw ->
                    val parsed = YtClientDomBridge.parseTracksJson(raw)
                    if (parsed.isNotEmpty()) {
                        onCatalogDiscovered.invoke(parsed)
                    }
                }
            }
        }
    }

    DisposableEffect(Unit) {
        stats.reset()
        onDispose {
            onWebViewReady?.invoke(null)
            runCatching { webViewRef?.stopLoading() }
            runCatching { webViewRef?.destroy() }
        }
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF15181F),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.09f)),
        modifier = modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0E1015))
        ) {
        // Liquid Glass top chrome bar
        Surface(
            color = Color(0xFF15181F),
            border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 44.dp circular glass back button
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier
                        .size(44.dp)
                        .clickable {
                            val wv = webViewRef
                            if (wv != null && wv.canGoBack()) {
                                wv.goBack()
                            } else {
                                onExit()
                            }
                        }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Music / Video Liquid Glass mode capsule
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.06f),
                    border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val modes = listOf("Music" to true, "Video" to false)
                        modes.forEach { (label, isMusic) ->
                            val selected = useMusicMode == isMusic
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(if (selected) accentColor else Color.Transparent)
                                    .clickable {
                                        if (useMusicMode != isMusic) {
                                            useMusicMode = isMusic
                                            val nextUrl = if (isMusic) "https://music.youtube.com" else "https://m.youtube.com"
                                            webViewRef?.loadUrl(nextUrl)
                                        }
                                    }
                                    .padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) LiquidColors.contentOnAccent(accentColor) else LiquidColors.TextSecondary,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Live Shield Pill
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (shieldEnabled) accentColor.copy(alpha = 0.20f) else Color.White.copy(alpha = 0.08f),
                    border = BorderStroke(0.75.dp, if (shieldEnabled) accentColor.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier.clickable { showShieldSheet = true }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = "Shield Status",
                            tint = if (shieldEnabled) accentColor else LiquidColors.TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = if (shieldEnabled) "$blockedTotal" else "Off",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Like current track button (auto-links to YouTube Liked playlist)
                if (onLikeCurrentTrack != null) {
                    val isCurrentlyLiked = activeVideoId.isNotBlank() && activeVideoId in likedVideoIds
                    Surface(
                        shape = CircleShape,
                        color = if (isCurrentlyLiked) Color(0x33FF4D6D) else Color.White.copy(alpha = 0.08f),
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(enabled = activeVideoId.isNotBlank()) {
                                onLikeCurrentTrack(
                                    activeVideoId,
                                    activeTitle.ifBlank { "YouTube Track" },
                                    activeArtist.ifBlank { "YouTube Music" },
                                    activeArtwork,
                                    activeDurationMs
                                )
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isCurrentlyLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = "Like Current Song",
                                tint = when {
                                    isCurrentlyLiked -> Color(0xFFFF4D6D)
                                    activeVideoId.isNotBlank() -> Color.White
                                    else -> Color.White.copy(alpha = 0.35f)
                                },
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Reload button
                Surface(
                    shape = CircleShape,
                    color = Color.White.copy(alpha = 0.08f),
                    modifier = Modifier
                        .size(40.dp)
                        .clickable { webViewRef?.reload() }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reload",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
                color = accentColor,
                trackColor = Color.Transparent
            )
        }

        // Full-bleed hardened sandbox WebView with smooth touch, pinch-zoom & scroll
        AndroidView(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(android.graphics.Color.parseColor("#0E1015"))
                    WebSandboxHardener.applySandboxSettings(this)
                    settings.mediaPlaybackRequiresUserGesture = false
                    webChromeClient = WebChromeClient()
                    webViewClient = HardenedSandboxWebViewClient(
                        filterEngine = filterEngine,
                        stats = stats,
                        isShieldEnabled = { shieldEnabled },
                        customSelectorsProvider = {
                            com.prathyushin.musicgallery.webshield.CosmeticAndScriptletShield.YOUTUBE_COSMETIC_SELECTORS
                        },
                        onStatsChanged = { blockedTotal = stats.totalBlocked() },
                        onLoadingChanged = { loading -> isLoading = loading }
                    )
                    webViewRef = this
                    onWebViewReady?.invoke(this)
                    loadUrl(targetUrl)
                }
            }
        )
        }
    }

    if (showShieldSheet) {
        AlertDialog(
            onDismissRequest = { showShieldSheet = false },
            containerColor = Color(0xFF15181F),
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(accentColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Shield,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "YT Client Shield",
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (shieldEnabled) "Active protection" else "Protection paused",
                            style = MaterialTheme.typography.labelSmall,
                            color = LiquidColors.TextSecondary
                        )
                    }
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Ad & Tracker Shield", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Switch(
                            checked = shieldEnabled,
                            onCheckedChange = { enabled ->
                                shieldEnabled = enabled
                                webViewRef?.reload()
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = LiquidColors.contentOnAccent(accentColor),
                                checkedTrackColor = accentColor
                            )
                        )
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = Color.White.copy(alpha = 0.08f))
                    Text(
                        text = "Blocked this session: $blockedTotal (${stats.networkBlocked.get()} ads, ${stats.popupsBlocked.get()} pop-ups, ${stats.trackersStripped.get()} trackers)",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        WebSandboxHardener.wipeSandboxSession(webViewRef)
                        stats.reset()
                        blockedTotal = 0
                        showShieldSheet = false
                        webViewRef?.loadUrl(targetUrl)
                    }
                ) {
                    Text("Clear Session")
                }
            },
            dismissButton = {
                TextButton(onClick = { showShieldSheet = false }) {
                    Text("Done")
                }
            }
        )
    }
}
