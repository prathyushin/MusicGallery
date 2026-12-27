package com.prathyushin.musicgallery.ui.screens

import android.view.ViewGroup
import android.webkit.WebView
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
import com.prathyushin.musicgallery.webshield.HardenedSandboxWebViewClient
import com.prathyushin.musicgallery.webshield.SandboxedSite
import com.prathyushin.musicgallery.webshield.SandboxedSiteStore
import com.prathyushin.musicgallery.webshield.ShieldSessionStats
import com.prathyushin.musicgallery.webshield.WebSandboxHardener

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
                WebView(ctx).apply {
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
