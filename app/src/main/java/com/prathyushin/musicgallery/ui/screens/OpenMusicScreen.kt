package com.prathyushin.musicgallery.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.VisibilityOff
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.prathyushin.musicgallery.data.AudiusCatalogClient
import com.prathyushin.musicgallery.data.CcMixterCatalogClient
import com.prathyushin.musicgallery.data.JamendoCatalogClient
import com.prathyushin.musicgallery.data.LegalCatalogTrack
import com.prathyushin.musicgallery.data.LibriVoxCatalogClient
import com.prathyushin.musicgallery.data.LicensingReportStore
import com.prathyushin.musicgallery.data.MusopenCommonsClient
import com.prathyushin.musicgallery.data.OpenMusicCatalog
import com.prathyushin.musicgallery.data.OpenMusicCategory
import com.prathyushin.musicgallery.data.OpenMusicItem
import com.prathyushin.musicgallery.data.OpenverseAudioClient
import com.prathyushin.musicgallery.data.PodcastIndexClient
import com.prathyushin.musicgallery.data.RadioMusicCatalogClient
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import kotlinx.coroutines.launch

private val TurquoiseSea = Color(0xFF64DBE8)
private val ElectricCobalt = Color(0xFF3781FC)

private enum class OpenCatalogProvider(val label: String) {
    SONGS("Songs"),
    LIVE_RADIO("Live Radio"),
    ARCHIVE("Archive & FMA"),
    CCMIXTER("ccMixter"),
    MUSOPEN("Classical"),
    LIBRIVOX("Audiobooks"),
    OPENVERSE("Sounds & SFX"),
    JAMENDO("Jamendo"),
    PODCASTS("Podcasts")
}

enum class OpenMusicQuickFilter(
    val label: String,
    val songQuery: String,
    val radioQuery: String
) {
    TRENDING("Trending", "", ""),
    MALAYALAM("Malayalam", "malayalam", "malayalam"),
    HINDI("Hindi", "hindi", "hindi"),
    TAMIL("Tamil", "tamil", "tamil"),
    TELUGU("Telugu", "telugu", "telugu"),
    KANNADA("Kannada", "kannada", "kannada"),
    PUNJABI("Punjabi", "punjabi", "punjabi"),
    ENGLISH("English", "english pop", "english"),
    HIP_HOP("Hip Hop", "hip hop", "hip hop"),
    JAZZ("Jazz", "jazz", "jazz"),
    POP("Pop", "pop vocal", "pop"),
    ROCK("Rock", "rock", "rock"),
    INDIE("Indie", "indie", "indie"),
    CLASSICAL("Classical", "classical", "classical"),
    LOFI("Lo-Fi", "lofi", "lofi")
}

private fun formatCatalogDuration(durationMs: Long): String {
    if (durationMs <= 0L) return ""
    val totalSec = durationMs / 1000L
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return "%d:%02d".format(mins, secs)
}

@Composable
fun OpenMusicScreen(
    accentColor: Color,
    currentTrackId: Long?,
    onPlayStreamTrack: (Track) -> Unit,
    onDownloadStreamTrack: (Track) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val reportStore = remember(context) { LicensingReportStore(context) }
    val scope = rememberCoroutineScope()
    var selectedProvider by remember { mutableStateOf(OpenCatalogProvider.SONGS) }
    var selectedQuickFilter by remember { mutableStateOf(OpenMusicQuickFilter.TRENDING) }
    var selectedCategory by remember { mutableStateOf(OpenMusicCategory.MALAYALAM) }
    var searchInput by remember { mutableStateOf("") }
    var activeQuery by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<OpenMusicItem>>(emptyList()) }
    var directTracks by remember { mutableStateOf<List<LegalCatalogTrack>>(emptyList()) }
    var hiddenKeys by remember { mutableStateOf(reportStore.getHiddenIds()) }
    var loading by remember { mutableStateOf(true) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var resolvingId by remember { mutableStateOf<String?>(null) }
    var downloadingId by remember { mutableStateOf<String?>(null) }
    var attributionTrack by remember { mutableStateOf<LegalCatalogTrack?>(null) }

    fun loadCatalog(
        cat: OpenMusicCategory,
        query: String,
        provider: OpenCatalogProvider = selectedProvider,
        quickFilter: OpenMusicQuickFilter = selectedQuickFilter
    ) {
        loading = true
        errorText = null
        scope.launch {
            if (provider == OpenCatalogProvider.ARCHIVE) {
                directTracks = emptyList()
                val archiveQuery = query.ifBlank { quickFilter.songQuery }
                OpenMusicCatalog.fetchCatalog(category = cat, userQuery = archiveQuery, limit = 24)
                    .onSuccess { list ->
                        items = list.filterNot { "${provider.name}:${it.identifier}" in hiddenKeys }
                        loading = false
                        if (items.isEmpty()) {
                            errorText = "No open-licensed tracks matched. Try another language, genre, or keyword."
                        }
                    }
                    .onFailure { err ->
                        loading = false
                        errorText = "Couldn't reach Internet Archive (${err.message ?: "offline"}). Check connection and retry."
                    }
            } else {
                items = emptyList()
                val effectiveSongQuery = query.ifBlank { quickFilter.songQuery }
                val effectiveRadioQuery = query.ifBlank { quickFilter.radioQuery }
                val res = when (provider) {
                    OpenCatalogProvider.SONGS -> {
                        val primary = AudiusCatalogClient.searchTracks(effectiveSongQuery, 30)
                        val primaryList = primary.getOrNull().orEmpty()
                        if (primaryList.isNotEmpty() || effectiveSongQuery.isBlank()) {
                            primary
                        } else {
                            // Seamless fallback to Live Radio stations if a niche language query has zero hits
                            RadioMusicCatalogClient.searchMusicStations(effectiveRadioQuery, 20)
                        }
                    }
                    OpenCatalogProvider.LIVE_RADIO ->
                        RadioMusicCatalogClient.searchMusicStations(effectiveRadioQuery, 30)
                    OpenCatalogProvider.OPENVERSE ->
                        OpenverseAudioClient.searchAudio(effectiveSongQuery.ifBlank { "ambient lofi piano" }, 20)
                            .map { list -> list.map { it.toLegalCatalogTrack() } }
                    OpenCatalogProvider.CCMIXTER -> CcMixterCatalogClient.searchTracks(effectiveSongQuery, 24)
                    OpenCatalogProvider.MUSOPEN -> MusopenCommonsClient.searchRecordings(effectiveSongQuery.ifBlank { "Musopen" }, 20)
                    OpenCatalogProvider.LIBRIVOX -> LibriVoxCatalogClient.searchAudiobooks(query, 15)
                    OpenCatalogProvider.JAMENDO -> JamendoCatalogClient.searchTracks(context, effectiveSongQuery, 30)
                    OpenCatalogProvider.PODCASTS -> PodcastIndexClient.searchPodcasts(context, effectiveSongQuery)
                    OpenCatalogProvider.ARCHIVE -> Result.success(emptyList())
                }
                res.onSuccess { list ->
                    directTracks = list.filterNot { "${provider.name}:${it.id}" in hiddenKeys }
                    loading = false
                    if (directTracks.isEmpty()) {
                        errorText = "No songs matched in ${provider.label}. Try searching Malayalam, Hindi, English, Hip Hop, or Jazz."
                    }
                }.onFailure { err ->
                    loading = false
                    errorText = "Couldn't reach ${provider.label} (${err.message ?: "offline"}). Check connection and retry."
                }
            }
        }
    }

    LaunchedEffect(selectedProvider, selectedCategory, selectedQuickFilter, activeQuery) {
        loadCatalog(selectedCategory, activeQuery, selectedProvider, selectedQuickFilter)
    }

    attributionTrack?.let { infoTrack ->
        AlertDialog(
            onDismissRequest = { attributionTrack = null },
            title = { Text("License & Attribution", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(infoTrack.title, fontWeight = FontWeight.SemiBold)
                    Text("Creator: ${infoTrack.artist}", style = MaterialTheme.typography.bodySmall)
                    Text("Source: ${infoTrack.provider} · ${infoTrack.licenseBadge}", style = MaterialTheme.typography.bodySmall)
                    Text(
                        infoTrack.attributionText.ifBlank {
                            "\"${infoTrack.title}\" by ${infoTrack.artist} (${infoTrack.licenseBadge})"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    Text(
                        if (infoTrack.downloadAllowed) "Offline saving is permitted under this track's license."
                        else "Streaming only — offline download is disabled to honor this license.",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (infoTrack.downloadAllowed) TurquoiseSea else ElectricCobalt
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { attributionTrack = null }) {
                    Text("Done")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        val key = "${selectedProvider.name}:${infoTrack.id}"
                        reportStore.hideItem(key, "Reported via Attribution sheet")
                        hiddenKeys = reportStore.getHiddenIds()
                        directTracks = directTracks.filterNot { it.id == infoTrack.id }
                        attributionTrack = null
                    }
                ) {
                    Text("Report & Hide")
                }
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        contentPadding = PaddingValues(top = 12.dp, bottom = 165.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "OPEN MUSIC · SONGS, RADIO & CREATIVE COMMONS",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp
                            ),
                            color = accentColor
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Free Internet Music",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = "Stream Malayalam, Hindi, Tamil, English, Hip Hop, Jazz & live radio — ad-free.",
                        style = MaterialTheme.typography.bodySmall,
                        color = LiquidColors.TextSecondary
                    )
                }
                IconButton(onClick = { loadCatalog(selectedCategory, activeQuery, selectedProvider, selectedQuickFilter) }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = LiquidColors.TextPrimary)
                }
            }
        }

        item {
            OutlinedTextField(
                value = searchInput,
                onValueChange = { searchInput = it },
                singleLine = true,
                placeholder = {
                    Text(
                        "Search Malayalam, Hindi, English, Hip Hop, Jazz, artists…",
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = accentColor) },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (searchInput.isNotBlank() || activeQuery.isNotBlank()) {
                            IconButton(
                                onClick = {
                                    searchInput = ""
                                    activeQuery = ""
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear search",
                                    tint = LiquidColors.TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                        if (searchInput.isNotBlank()) {
                            Text(
                                text = "Search",
                                color = accentColor,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier
                                    .clickable { activeQuery = searchInput.trim() }
                                    .padding(end = 12.dp, top = 6.dp, bottom = 6.dp)
                            )
                        }
                    }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { activeQuery = searchInput.trim() }),
                shape = RoundedCornerShape(20.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = Color(0x33FFFFFF),
                    focusedTextColor = LiquidColors.TextPrimary,
                    unfocusedTextColor = LiquidColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }

        // Language & Genre Quick-Filter Chips (Malayalam, Hindi, Tamil, Telugu, English, Hip Hop, Jazz, etc.)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(OpenMusicQuickFilter.entries) { filter ->
                    val selected = filter == selectedQuickFilter && activeQuery.isBlank()
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(if (selected) accentColor else Color(0x22FFFFFF))
                            .clickable {
                                activeQuery = ""
                                searchInput = ""
                                selectedQuickFilter = filter
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = filter.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) LiquidColors.Background else LiquidColors.TextPrimary
                        )
                    }
                }
            }
        }

        // Source / Provider Tabs (Songs first!)
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(OpenCatalogProvider.entries) { prov ->
                    val selected = prov == selectedProvider
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) accentColor.copy(alpha = 0.24f) else LiquidColors.GlassDarkFill)
                            .clickable { selectedProvider = prov }
                            .padding(horizontal = 12.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = prov.label,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = if (selected) accentColor else LiquidColors.TextSecondary
                        )
                    }
                }
            }
        }

        if (selectedProvider == OpenCatalogProvider.ARCHIVE) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(OpenMusicCategory.entries) { cat ->
                        val selected = cat == selectedCategory && activeQuery.isBlank()
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (selected) accentColor.copy(alpha = 0.22f) else Color(0x1AFFFFFF))
                                .clickable {
                                    activeQuery = ""
                                    searchInput = ""
                                    selectedQuickFilter = OpenMusicQuickFilter.TRENDING
                                    selectedCategory = cat
                                }
                                .padding(horizontal = 12.dp, vertical = 7.dp)
                        ) {
                            Text(
                                text = cat.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (selected) accentColor else LiquidColors.TextSecondary
                            )
                        }
                    }
                }
            }
        }

        if (loading) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = accentColor)
                        Spacer(Modifier.height(12.dp))
                        val label = activeQuery.ifBlank { selectedQuickFilter.label }
                        Text("Finding $label ${selectedProvider.label.lowercase()}…", color = LiquidColors.TextSecondary)
                    }
                }
            }
        } else if (errorText != null) {
            item {
                LiquidGlassContainer(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = errorText.orEmpty(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = LiquidColors.TextPrimary
                        )
                        Text(
                            text = "Tap to retry",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = accentColor,
                            modifier = Modifier.clickable {
                                loadCatalog(selectedCategory, activeQuery, selectedProvider, selectedQuickFilter)
                            }
                        )
                    }
                }
            }
        } else if (selectedProvider != OpenCatalogProvider.ARCHIVE) {
            items(directTracks, key = { "${it.provider}_${it.id}" }) { catTrack ->
                val trackObj = remember(catTrack) { catTrack.toTrack() }
                val isPlayingThis = currentTrackId == trackObj.id
                val pillColor = if (catTrack.downloadAllowed) TurquoiseSea else ElectricCobalt
                val durationLabel = remember(catTrack.durationMs) { formatCatalogDuration(catTrack.durationMs) }
                val pillLabel = when {
                    durationLabel.isNotEmpty() -> durationLabel
                    catTrack.downloadAllowed -> "Offline Ready"
                    else -> "Live Stream"
                }

                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPlayStreamTrack(trackObj) },
                    shape = RoundedCornerShape(22.dp),
                    tint = if (isPlayingThis) accentColor.copy(alpha = 0.16f) else LiquidColors.GlassDarkFill
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x28FFFFFF)),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = catTrack.artworkUrl,
                                contentDescription = catTrack.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = catTrack.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isPlayingThis) accentColor else LiquidColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = catTrack.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(pillColor.copy(alpha = 0.18f))
                                        .clickable { attributionTrack = catTrack }
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = pillLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = pillColor
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(accentColor.copy(alpha = 0.14f))
                                        .clickable { attributionTrack = catTrack }
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = catTrack.licenseBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = accentColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { attributionTrack = catTrack }) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = "License & Attribution",
                                tint = LiquidColors.TextSecondary
                            )
                        }
                        if (catTrack.downloadAllowed) {
                            IconButton(onClick = { onDownloadStreamTrack(trackObj) }) {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Save offline",
                                    tint = TurquoiseSea
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Stream",
                                tint = LiquidColors.Background,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        } else {
            items(items, key = { it.identifier }) { item ->
                val expectedId = remember(item.identifier) { OpenMusicCatalog.deterministicStreamId(item.identifier) }
                val isPlayingThis = currentTrackId == expectedId
                val isResolving = resolvingId == item.identifier
                val isDownloading = downloadingId == item.identifier

                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = !isResolving) {
                            resolvingId = item.identifier
                            scope.launch {
                                OpenMusicCatalog.resolvePlayableTrack(item)
                                    .onSuccess { track -> onPlayStreamTrack(track) }
                                    .onFailure { err -> errorText = "Stream unavailable: ${err.message}" }
                                resolvingId = null
                            }
                        },
                    shape = RoundedCornerShape(22.dp),
                    tint = if (isPlayingThis) accentColor.copy(alpha = 0.16f) else LiquidColors.GlassDarkFill
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color(0x28FFFFFF)),
                            contentAlignment = Alignment.Center
                        ) {
                            AsyncImage(
                                model = item.artworkUrl,
                                contentDescription = item.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isPlayingThis) accentColor else LiquidColors.TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = item.creator,
                                style = MaterialTheme.typography.bodySmall,
                                color = LiquidColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(TurquoiseSea.copy(alpha = 0.18f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = "Offline Ready",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = TurquoiseSea
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(accentColor.copy(alpha = 0.14f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = item.licenseBadge,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = accentColor
                                    )
                                }
                            }
                        }
                        IconButton(
                            onClick = {
                                val key = "${selectedProvider.name}:${item.identifier}"
                                reportStore.hideItem(key)
                                hiddenKeys = reportStore.getHiddenIds()
                                items = items.filterNot { it.identifier == item.identifier }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = "Hide / Report licensing issue",
                                tint = LiquidColors.TextSecondary
                            )
                        }
                        IconButton(
                            enabled = !isDownloading,
                            onClick = {
                                downloadingId = item.identifier
                                scope.launch {
                                    OpenMusicCatalog.resolvePlayableTrack(item)
                                        .onSuccess { track -> onDownloadStreamTrack(track) }
                                    downloadingId = null
                                }
                            }
                        ) {
                            if (isDownloading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = TurquoiseSea)
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Download,
                                    contentDescription = "Save offline",
                                    tint = TurquoiseSea
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(accentColor),
                            contentAlignment = Alignment.Center
                        ) {
                            if (isResolving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp,
                                    color = LiquidColors.Background
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Stream",
                                    tint = LiquidColors.Background,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        item {
            CulturalArchivesSection(accentColor = accentColor)
        }
    }
}
