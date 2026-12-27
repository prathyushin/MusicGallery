package com.prathyushin.musicgallery.youtube.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.explorer.api.ExplorerFeatureFlags
import com.prathyushin.musicgallery.youtube.data.YoutubeCatalogRepository
import com.prathyushin.musicgallery.youtube.data.YoutubeSearchResult
import com.prathyushin.musicgallery.youtube.data.YoutubeTempCache
import com.prathyushin.musicgallery.youtube.data.YoutubeTrackItem
import com.prathyushin.musicgallery.youtube.domain.SearchYoutubeTracksUseCase
import kotlinx.coroutines.launch

private val SurfaceCard = Color(0xFF151821)
private val SurfaceBorder = Color(0x26FFFFFF)
private val TextPrimary = Color(0xFFF5F7FA)
private val TextSecondary = Color(0xB3C7D0DC)

@Composable
internal fun YoutubeExplorerScreen(
    accentColor: Color,
    onRequestPauseMainPlayer: () -> Unit,
    onFallbackToOpenCatalogs: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val searchUseCase = remember { SearchYoutubeTracksUseCase() }

    var warningAcknowledged by remember {
        mutableStateOf(ExplorerFeatureFlags.hasAcknowledgedWarning(context))
    }
    var query by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<YoutubeTrackItem>>(emptyList()) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var missingApiKeyQuery by remember { mutableStateOf<String?>(null) }
    var showApiKeyDialog by remember { mutableStateOf(false) }
    var apiKeyInput by remember { mutableStateOf(YoutubeCatalogRepository.getApiKey(context)) }
    var cacheStats by remember { mutableStateOf(YoutubeTempCache.stats(context)) }

    fun openExternalUrl(url: String) {
        onRequestPauseMainPlayer()
        runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }.onFailure {
            Toast.makeText(context, "Could not open YouTube Music link.", Toast.LENGTH_SHORT).show()
        }
    }

    fun runSearch() {
        val clean = query.trim()
        if (clean.length < 2) {
            errorMessage = "Type at least 2 characters to search."
            return
        }
        scope.launch {
            isLoading = true
            errorMessage = null
            missingApiKeyQuery = null
            when (val res = searchUseCase(context, clean)) {
                is YoutubeSearchResult.Success -> {
                    items = res.items
                    cacheStats = YoutubeTempCache.stats(context)
                    if (res.items.isEmpty()) {
                        errorMessage = "No YouTube music results found for \"$clean\"."
                    }
                }
                is YoutubeSearchResult.MissingApiKey -> {
                    items = emptyList()
                    missingApiKeyQuery = res.query
                }
                is YoutubeSearchResult.Error -> {
                    items = emptyList()
                    errorMessage = res.message
                }
            }
            isLoading = false
        }
    }

    if (!warningAcknowledged) {
        AlertDialog(
            onDismissRequest = onFallbackToOpenCatalogs,
            containerColor = SurfaceCard,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.WarningAmber,
                    contentDescription = null,
                    tint = Color(0xFFF59E0B),
                    modifier = Modifier.size(28.dp)
                )
            },
            title = {
                Text(
                    text = "Experimental YouTube Explorer",
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "This section runs in an isolated, disposable module:\n\n" +
                        "• Tracks are never mixed into your local Library or Offline Downloads.\n" +
                        "• Uses a separate temporary metadata cache that you can clear anytime.\n" +
                        "• No Google account sign-in is required; playback hands off cleanly and pauses your main queue.\n\n" +
                        "You can disable this module anytime from Settings.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    lineHeight = 19.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        ExplorerFeatureFlags.setWarningAcknowledged(context, true)
                        warningAcknowledged = true
                    }
                ) {
                    Text("Continue", color = accentColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = onFallbackToOpenCatalogs) {
                    Text("Back to Open Catalogs", color = TextSecondary)
                }
            }
        )
    }

    if (showApiKeyDialog) {
        AlertDialog(
            onDismissRequest = { showApiKeyDialog = false },
            containerColor = SurfaceCard,
            title = {
                Text("YouTube Data API v3 Key", color = TextPrimary, fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Optional: paste your own YouTube Data API v3 key for in-app search results without signing in. Stored only inside this isolated module.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = apiKeyInput,
                        onValueChange = { apiKeyInput = it },
                        singleLine = true,
                        placeholder = { Text("AIza...", style = MaterialTheme.typography.bodySmall) },
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = SurfaceBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        YoutubeCatalogRepository.saveApiKey(context, apiKeyInput)
                        showApiKeyDialog = false
                        if (query.trim().length >= 2) runSearch()
                    }
                ) {
                    Text("Save Key", color = accentColor, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showApiKeyDialog = false }) {
                    Text("Cancel", color = TextSecondary)
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 160.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(SurfaceCard)
                    .border(0.75.dp, SurfaceBorder, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "YouTube Music · Isolated",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = TextPrimary
                        )
                        Text(
                            text = "Anonymous search · Separate temp cache · Zero library mixing",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                    IconButton(onClick = { showApiKeyDialog = true }) {
                        Icon(
                            imageVector = Icons.Rounded.Key,
                            contentDescription = "Configure YouTube API Key",
                            tint = accentColor
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        placeholder = { Text("Search tracks or artists on YouTube", color = TextSecondary) },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = SurfaceBorder,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary
                        )
                    )
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(accentColor.copy(alpha = 0.20f))
                            .clickable { runSearch() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Search",
                            tint = accentColor
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    val kb = (cacheStats.totalBytes / 1024L).coerceAtLeast(0L)
                    Text(
                        text = "Temp cache: ${cacheStats.fileCount} items · ${kb} KB",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                YoutubeTempCache.clearAll(context)
                                cacheStats = YoutubeTempCache.stats(context)
                                Toast.makeText(context, "Cleared YouTube temporary cache", Toast.LENGTH_SHORT).show()
                            }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = "Clear temp cache",
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text("Clear Cache", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                }
            }
        }

        if (isLoading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = accentColor)
                }
            }
        }

        if (missingApiKeyQuery != null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(SurfaceCard)
                        .border(0.75.dp, SurfaceBorder, RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "No YouTube Data API key configured",
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Add a free YouTube Data API v3 key for in-app search results, or open this search directly in YouTube Music.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        TextButton(onClick = { showApiKeyDialog = true }) {
                            Text("Add API Key", color = accentColor, fontWeight = FontWeight.Bold)
                        }
                        TextButton(
                            onClick = {
                                openExternalUrl(YoutubeCatalogRepository.buildOfficialSearchUrl(missingApiKeyQuery!!))
                            }
                        ) {
                            Text("Open in YouTube Music", color = TextPrimary)
                        }
                    }
                }
            }
        }

        if (errorMessage != null) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color(0x26EF4444))
                        .border(0.75.dp, Color(0x55EF4444), RoundedCornerShape(18.dp))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        color = TextPrimary,
                        style = MaterialTheme.typography.bodySmall
                    )
                    TextButton(onClick = onFallbackToOpenCatalogs) {
                        Text("Switch back to Open Catalogs", color = accentColor, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        items(items, key = { it.videoId }) { track ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(SurfaceCard)
                    .border(0.75.dp, SurfaceBorder, RoundedCornerShape(16.dp))
                    .clickable { openExternalUrl(track.musicWatchUrl) }
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFF202533)),
                    contentAlignment = Alignment.Center
                ) {
                    if (track.thumbnailUrl.isNotBlank()) {
                        AsyncImage(
                            model = track.thumbnailUrl,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = TextSecondary
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        color = TextPrimary,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = track.channelTitle,
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { openExternalUrl(track.musicWatchUrl) }) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Open in YouTube Music",
                        tint = accentColor
                    )
                }
                IconButton(onClick = { openExternalUrl(track.webWatchUrl) }) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open on YouTube",
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}
