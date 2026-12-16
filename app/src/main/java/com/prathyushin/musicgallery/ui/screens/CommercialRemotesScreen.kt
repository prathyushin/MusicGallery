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
import com.prathyushin.musicgallery.data.CommercialRemotesStore
import com.prathyushin.musicgallery.data.DesktopLanRemoteClient
import com.prathyushin.musicgallery.data.WebVideoCompanionHelper
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import kotlinx.coroutines.launch

private enum class CommercialRemoteTab(val label: String) {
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

    var selectedTab by rememberSaveable { mutableStateOf(CommercialRemoteTab.SOLOIST_LAN) }

    val initialSoloist = remember { store.loadSoloistConfig() }
    var soloistHost by rememberSaveable { mutableStateOf(initialSoloist.hostUrl) }
    var soloistKey by rememberSaveable { mutableStateOf(initialSoloist.apiKey) }
    var soloistStatus by remember { mutableStateOf<String?>(null) }

    var ytUrlInput by rememberSaveable { mutableStateOf("") }
    var activeVideoId by rememberSaveable { mutableStateOf<String?>(null) }
    var ytWebView by remember { mutableStateOf<WebView?>(null) }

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

        if (selectedTab == CommercialRemoteTab.SOLOIST_LAN) {
            item {
                LiquidGlassContainer(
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
                LiquidGlassContainer(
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
    }
}
