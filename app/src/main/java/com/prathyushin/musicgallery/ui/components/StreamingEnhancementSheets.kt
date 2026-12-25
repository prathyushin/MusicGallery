package com.prathyushin.musicgallery.ui.components

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.viewinterop.AndroidView
import com.prathyushin.musicgallery.data.CommercialRemotesStore
import com.prathyushin.musicgallery.data.CrossCatalogOriginalMatcher
import com.prathyushin.musicgallery.data.InputSanitizer
import com.prathyushin.musicgallery.data.OriginalMatchCandidate
import com.prathyushin.musicgallery.data.StreamQualityAndPrefetchEngine
import com.prathyushin.musicgallery.data.StreamQualityPolicyStore
import com.prathyushin.musicgallery.data.StreamQualitySettings
import com.prathyushin.musicgallery.data.StreamQualityTier
import com.prathyushin.musicgallery.data.WebVideoCompanionHelper
import com.prathyushin.musicgallery.data.YouTubeChapterParser
import com.prathyushin.musicgallery.data.YouTubeDataApiClient
import com.prathyushin.musicgallery.data.YouTubeVideoChapter
import com.prathyushin.musicgallery.data.YouTubeVideoResult
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import kotlinx.coroutines.launch
import java.net.URLEncoder

/**
 * Now Playing -> Official Music Video / Live Performance companion sheet.
 * Uses the user's BYOK YouTube Data API v3 key + official YouTube IFrame embed,
 * parses timestamped chapters for concerts/sets, and provides 1-tap handoff to YouTube Music.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MusicVideoCompanionSheet(
    track: Track,
    accentColor: Color,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val store = remember(context) { CommercialRemotesStore(context) }
    val scope = rememberCoroutineScope()
    val readableAccent = LiquidColors.readableAccent(accentColor)
    val onAccent = LiquidColors.contentOnAccent(accentColor)

    var apiKey by remember { mutableStateOf(store.loadYouTubeApiKey()) }
    var searchResults by remember { mutableStateOf<List<YouTubeVideoResult>>(emptyList()) }
    var selectedVideo by remember { mutableStateOf<YouTubeVideoResult?>(null) }
    var chapters by remember { mutableStateOf<List<YouTubeVideoChapter>>(emptyList()) }
    var manualUrl by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun loadVideoAndChapters(video: YouTubeVideoResult) {
        selectedVideo = video
        chapters = YouTubeChapterParser.parseChapters(video.description)
        if (apiKey.isNotBlank()) {
            scope.launch {
                YouTubeDataApiClient.fetchVideoDescription(video.videoId, apiKey).onSuccess { fullDesc ->
                    val parsed = YouTubeChapterParser.parseChapters(fullDesc)
                    if (parsed.isNotEmpty()) chapters = parsed
                }
            }
        }
    }

    fun runSearch(customQuery: String) {
        if (apiKey.isBlank()) {
            statusMsg = "Add your YouTube Data API v3 key below, or open directly in YouTube."
            return
        }
        loading = true
        statusMsg = null
        scope.launch {
            YouTubeDataApiClient.searchMusicVideos(customQuery, apiKey, maxResults = 6)
                .onSuccess { list ->
                    searchResults = list
                    if (list.isNotEmpty()) {
                        loadVideoAndChapters(list.first())
                    } else {
                        statusMsg = "No official video matches found for this track."
                    }
                }
                .onFailure { err ->
                    statusMsg = err.message ?: "YouTube API search failed."
                }
            loading = false
        }
    }

    LaunchedEffect(track.id) {
        if (apiKey.isNotBlank()) {
            runSearch("${track.title} ${track.artist} official music video")
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.onPause()
            webViewRef?.destroy()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.SmartDisplay,
                contentDescription = null,
                tint = readableAccent,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Music Video Companion",
                    style = MaterialTheme.typography.titleMedium,
                    color = LiquidColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "${track.title} · ${track.artist}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = LiquidColors.TextSecondary)
            }
        }

        // Quick mode chips: Official Video / Live Session / Open in YouTube Music
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "Official Video" to "${track.title} ${track.artist} official music video",
                "Live Performance" to "${track.title} ${track.artist} live performance",
                "Acoustic" to "${track.title} ${track.artist} acoustic session"
            ).forEach { (label, query) ->
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(accentColor.copy(alpha = 0.14f))
                        .border(1.dp, accentColor.copy(alpha = 0.30f), RoundedCornerShape(14.dp))
                        .clickable { runSearch(query) }
                        .padding(horizontal = 12.dp, vertical = 7.dp)
                ) {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = readableAccent)
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(LiquidColors.GlassDarkFill)
                    .border(1.dp, LiquidColors.GlassBorder, RoundedCornerShape(14.dp))
                    .clickable {
                        val q = URLEncoder.encode("${track.title} ${track.artist}", "UTF-8")
                        val url = selectedVideo?.let { "https://music.youtube.com/watch?v=${it.videoId}" }
                            ?: "https://music.youtube.com/search?q=$q"
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("YouTube Music", style = MaterialTheme.typography.labelMedium, color = LiquidColors.TextPrimary)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, tint = LiquidColors.TextSecondary, modifier = Modifier.size(14.dp))
                }
            }
        }

        if (loading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = accentColor, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Searching YouTube…", style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
            }
        }

        selectedVideo?.let { video ->
            val html = remember(video.videoId) { WebVideoCompanionHelper.buildIFrameHtml(video.videoId) }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black)
                    .border(1.dp, LiquidColors.GlassBorder, RoundedCornerShape(16.dp))
            ) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            settings.safeBrowsingEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    val target = request?.url?.toString().orEmpty()
                                    return !InputSanitizer.isAllowedWebEmbedUrl(target)
                                }
                            }
                            loadDataWithBaseURL(WebVideoCompanionHelper.EMBED_BASE_URL, html, "text/html", "UTF-8", null)
                            webViewRef = this
                        }
                    },
                    update = { wv ->
                        if (wv.tag != video.videoId) {
                            wv.tag = video.videoId
                            wv.loadDataWithBaseURL(WebVideoCompanionHelper.EMBED_BASE_URL, html, "text/html", "UTF-8", null)
                        }
                    },
                    modifier = Modifier.matchParentSize()
                )
            }
            Text(
                text = "${video.title} · ${video.channelTitle}",
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextPrimary,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        // Timestamped chapters parsed from description
        if (chapters.isNotEmpty()) {
            Text(
                text = "Chapters (${chapters.size})",
                style = MaterialTheme.typography.labelLarge,
                color = LiquidColors.TextSecondary,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                chapters.forEach { ch ->
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(LiquidColors.GlassDarkFill)
                            .border(1.dp, accentColor.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                            .clickable {
                                webViewRef?.evaluateJavascript(YouTubeChapterParser.buildIFrameSeekJs(ch.timestampSec), null)
                            }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${ch.formattedTime}  ${ch.title}",
                            style = MaterialTheme.typography.labelSmall,
                            color = LiquidColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (searchResults.size > 1) {
            Text(
                text = "Other Matches",
                style = MaterialTheme.typography.labelLarge,
                color = LiquidColors.TextSecondary
            )
            searchResults.take(4).forEach { item ->
                val isSelected = item.videoId == selectedVideo?.videoId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isSelected) accentColor.copy(alpha = 0.14f) else LiquidColors.GlassDarkFill.copy(alpha = 0.65f))
                        .clickable { loadVideoAndChapters(item) }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = readableAccent, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.channelTitle, style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary, maxLines = 1)
                    }
                }
            }
        }

        // Direct YouTube URL paste OR BYOK API Key setup
        if (apiKey.isBlank()) {
            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("YouTube API Key (Optional)") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor)
                        .clickable {
                            store.saveYouTubeApiKey(apiKey)
                            if (apiKey.isNotBlank()) runSearch("${track.title} ${track.artist} official music video")
                        }
                        .padding(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Text("Save & Search", style = MaterialTheme.typography.labelMedium, color = onAccent, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = manualUrl,
                onValueChange = { manualUrl = it },
                label = { Text("Or paste YouTube link / ID") },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(accentColor.copy(alpha = 0.16f))
                    .clickable {
                        val id = WebVideoCompanionHelper.extractVideoId(manualUrl)
                        if (id != null) {
                            loadVideoAndChapters(YouTubeVideoResult(id, track.title, track.artist))
                            statusMsg = null
                        } else {
                            statusMsg = "Enter a valid YouTube URL or 11-character video ID."
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Text("Load", style = MaterialTheme.typography.labelMedium, color = readableAccent, fontWeight = FontWeight.SemiBold)
            }
        }

        statusMsg?.let { msg ->
            Text(msg, style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * One-tap "Find Clean Original" cross-catalog matcher sheet.
 */
@Composable
fun FindCleanOriginalSheet(
    targetTrack: Track,
    localLibrary: List<Track>,
    accentColor: Color,
    onSelectOriginal: (Track) -> Unit,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val readableAccent = LiquidColors.readableAccent(accentColor)
    var loading by remember { mutableStateOf(true) }
    var matches by remember { mutableStateOf<List<OriginalMatchCandidate>>(emptyList()) }

    LaunchedEffect(targetTrack.id) {
        loading = true
        matches = CrossCatalogOriginalMatcher.searchCleanOriginalsAcrossCatalogs(context, targetTrack, localLibrary)
        loading = false
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.Verified, null, tint = readableAccent, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Find Clean Original",
                    style = MaterialTheme.typography.titleMedium,
                    color = LiquidColors.TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Query: ${CrossCatalogOriginalMatcher.buildCleanSearchQuery(targetTrack)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = LiquidColors.TextSecondary)
            }
        }

        if (loading) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = accentColor, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text("Scanning local library & open catalogs…", style = MaterialTheme.typography.bodySmall, color = LiquidColors.TextSecondary)
            }
        } else if (matches.isEmpty()) {
            Text(
                text = "No alternate clean originals were found across your local library or connected catalogs for this title.",
                style = MaterialTheme.typography.bodySmall,
                color = LiquidColors.TextSecondary
            )
        } else {
            matches.forEach { candidate ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(LiquidColors.GlassDarkFill.copy(alpha = 0.8f))
                        .border(1.dp, LiquidColors.GlassBorder, RoundedCornerShape(14.dp))
                        .clickable {
                            onSelectOriginal(candidate.track)
                            onClose()
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null, tint = readableAccent, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = candidate.track.title,
                            style = MaterialTheme.typography.bodyMedium,
                            color = LiquidColors.TextPrimary,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${candidate.track.artist} · ${candidate.sourceBadge}",
                            style = MaterialTheme.typography.labelSmall,
                            color = readableAccent,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

/**
 * Network-Aware Stream Quality, Gapless Pre-Buffering & Auto Catalog Fallback card
 * embedded inside NetworkAudioSettingsPage.
 */
@Composable
fun StreamQualitySettingsCard(accentColor: Color) {
    val context = LocalContext.current
    val store = remember(context) { StreamQualityPolicyStore(context) }
    var settings by remember { mutableStateOf(store.load()) }
    val onWifi = remember(context) { StreamQualityAndPrefetchEngine.isOnUnmeteredWifi(context) }
    val activeTier = StreamQualityAndPrefetchEngine.resolveActiveQualityTier(settings, onWifi)
    val readableAccent = LiquidColors.readableAccent(accentColor)
    val onAccent = LiquidColors.contentOnAccent(accentColor)

    fun update(newSettings: StreamQualitySettings) {
        settings = newSettings
        store.save(newSettings)
    }

    CalmSurfaceCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.HighQuality, null, tint = readableAccent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Stream Quality & Gapless Pre-Buffer",
                        style = MaterialTheme.typography.titleSmall,
                        color = LiquidColors.TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Active (${if (onWifi) "Wi-Fi" else "Cellular"}): ${activeTier.label}",
                        style = MaterialTheme.typography.labelSmall,
                        color = readableAccent
                    )
                }
            }

            Text("Wi-Fi Quality Cap", style = MaterialTheme.typography.labelMedium, color = LiquidColors.TextSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StreamQualityTier.entries.forEach { tier ->
                    val selected = settings.wifiQuality == tier
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) accentColor else LiquidColors.GlassDarkFill)
                            .clickable { update(settings.copy(wifiQuality = tier)) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = tier.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) onAccent else LiquidColors.TextPrimary,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            Text("Cellular Data Saver Cap", style = MaterialTheme.typography.labelMedium, color = LiquidColors.TextSecondary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StreamQualityTier.entries.forEach { tier ->
                    val selected = settings.cellularQuality == tier
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (selected) accentColor else LiquidColors.GlassDarkFill)
                            .clickable { update(settings.copy(cellularQuality = tier)) }
                            .padding(horizontal = 10.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = tier.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) onAccent else LiquidColors.TextPrimary,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Gapless Playback", style = MaterialTheme.typography.bodyMedium, color = LiquidColors.TextPrimary)
                    Text("Pre-warms upcoming online streams before transition", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                }
                Switch(
                    checked = settings.prefetchNextTrack,
                    onCheckedChange = { update(settings.copy(prefetchNextTrack = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = onAccent, checkedTrackColor = accentColor)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Smart Source Fallback", style = MaterialTheme.typography.bodyMedium, color = LiquidColors.TextPrimary)
                    Text("Automatically searches alternate clean streams if a node drops", style = MaterialTheme.typography.labelSmall, color = LiquidColors.TextSecondary)
                }
                Switch(
                    checked = settings.autoCatalogFallback,
                    onCheckedChange = { update(settings.copy(autoCatalogFallback = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = onAccent, checkedTrackColor = accentColor)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Online mix", style = MaterialTheme.typography.bodyMedium, color = LiquidColors.TextPrimary)
                    Text(
                        text = "${settings.onlineMixPercent}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = readableAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "Balances your local library with open online catalogs",
                    style = MaterialTheme.typography.labelSmall,
                    color = LiquidColors.TextSecondary
                )
                Slider(
                    value = settings.onlineMixPercent.toFloat(),
                    onValueChange = { v ->
                        val stepped = ((v / 5f).toInt() * 5).coerceIn(0, 100)
                        update(settings.copy(onlineMixPercent = stepped))
                    },
                    valueRange = 0f..100f,
                    steps = 19,
                    colors = SliderDefaults.colors(
                        thumbColor = accentColor,
                        activeTrackColor = accentColor
                    )
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Audio Cache Limit", style = MaterialTheme.typography.labelMedium, color = LiquidColors.TextSecondary)
                Text(
                    text = "Keeps finished and liked songs ready for instant replay",
                    style = MaterialTheme.typography.labelSmall,
                    color = LiquidColors.TextSecondary
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StreamQualitySettings.CACHE_CAP_PRESETS_MB.forEach { presetMb ->
                        val selected = settings.cacheCapMb == presetMb
                        val label = if (presetMb >= 1024) "${presetMb / 1024} GB" else "$presetMb MB"
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) accentColor else LiquidColors.GlassDarkFill)
                                .clickable {
                                    com.prathyushin.musicgallery.playback.DualAudioCacheManager.updateCacheCapMb(
                                        context,
                                        presetMb
                                    )
                                    update(settings.copy(cacheCapMb = presetMb))
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (selected) onAccent else LiquidColors.TextPrimary,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        }
                    }
                }
            }
        }
    }
}
