package com.prathyushin.musicgallery.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.webshield.ImportedYtPlaylist
import com.prathyushin.musicgallery.webshield.LinkedYtPlaylistRecord
import com.prathyushin.musicgallery.webshield.SavedYtPlaylistLinksStore
import com.prathyushin.musicgallery.webshield.YtZeroLoginPlaylistImporter
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YtZeroLoginSyncSheet(
    accentColor: Color,
    onDismiss: () -> Unit,
    onPlaylistImported: (ImportedYtPlaylist) -> Unit,
    onClearSandboxData: () -> Unit,
    onOpenPlaybackRecovery: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var urlInput by remember { mutableStateOf("") }
    var customNameInput by remember { mutableStateOf("") }
    var importing by remember { mutableStateOf(false) }
    var syncingAll by remember { mutableStateOf(false) }
    var syncingId by remember { mutableStateOf<String?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var linkedPlaylists by remember { mutableStateOf(SavedYtPlaylistLinksStore.loadAll(context)) }

    fun importOne(rawUrl: String, overrideName: String? = null) {
        if (importing || syncingAll) return
        importing = true
        errorMessage = null
        statusMessage = null
        scope.launch {
            val res = YtZeroLoginPlaylistImporter.fetchPublicOrUnlistedPlaylist(
                rawUrlOrId = rawUrl,
                customTitle = overrideName
            )
            res.onSuccess { imported ->
                onPlaylistImported(imported)
                linkedPlaylists = SavedYtPlaylistLinksStore.upsert(
                    context,
                    LinkedYtPlaylistRecord(
                        playlistId = imported.playlistId,
                        title = imported.title,
                        sourceUrl = imported.sourceUrl,
                        trackCount = imported.tracks.size,
                        lastSyncedAtMs = System.currentTimeMillis()
                    )
                )
                urlInput = ""
                customNameInput = ""
                statusMessage = "Imported \"${imported.title}\" (${imported.tracks.size} songs) into Library → Playlists"
            }.onFailure { err ->
                errorMessage = err.message ?: "Could not import playlist."
            }
            importing = false
        }
    }

    fun resyncRecord(record: LinkedYtPlaylistRecord) {
        if (syncingId != null || syncingAll) return
        syncingId = record.playlistId
        errorMessage = null
        statusMessage = null
        scope.launch {
            val res = YtZeroLoginPlaylistImporter.fetchPublicOrUnlistedPlaylist(
                rawUrlOrId = record.sourceUrl,
                customTitle = record.title
            )
            res.onSuccess { imported ->
                onPlaylistImported(imported)
                linkedPlaylists = SavedYtPlaylistLinksStore.upsert(
                    context,
                    record.copy(
                        trackCount = imported.tracks.size,
                        lastSyncedAtMs = System.currentTimeMillis()
                    )
                )
                statusMessage = "Synced \"${imported.title}\" (${imported.tracks.size} songs)"
            }.onFailure { err ->
                errorMessage = err.message ?: "Re-sync failed for ${record.title}."
            }
            syncingId = null
        }
    }

    fun resyncAll() {
        if (syncingAll || linkedPlaylists.isEmpty()) return
        syncingAll = true
        errorMessage = null
        statusMessage = null
        scope.launch {
            var syncedCount = 0
            var totalTracks = 0
            val snapshot = linkedPlaylists
            for (rec in snapshot) {
                val res = YtZeroLoginPlaylistImporter.fetchPublicOrUnlistedPlaylist(
                    rawUrlOrId = rec.sourceUrl,
                    customTitle = rec.title
                )
                res.onSuccess { imported ->
                    onPlaylistImported(imported)
                    linkedPlaylists = SavedYtPlaylistLinksStore.upsert(
                        context,
                        rec.copy(
                            trackCount = imported.tracks.size,
                            lastSyncedAtMs = System.currentTimeMillis()
                        )
                    )
                    syncedCount++
                    totalTracks += imported.tracks.size
                }
            }
            statusMessage = if (syncedCount > 0) {
                "Synced $syncedCount/${snapshot.size} playlists ($totalTracks tracks updated locally)"
            } else {
                "Couldn't refresh playlists right now. Check connection and retry."
            }
            syncingAll = false
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = LiquidColors.SurfaceElevated
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "YouTube Playlist Import",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = "Zero-Login · Unlisted & Public Link Sync",
                        style = MaterialTheme.typography.labelSmall,
                        color = accentColor
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close", tint = LiquidColors.TextSecondary)
                }
            }

            // Heavy Privacy Layer Banner
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF10B981).copy(alpha = 0.14f))
                    .border(0.8.dp, Color(0xFF10B981).copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color(0xFF10B981),
                    modifier = Modifier.size(18.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Heavy Privacy Protection Active",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Text(
                        text = "No Google login, no passwords, no cookies read. Playlists stay 100% local on your phone.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LiquidColors.TextSecondary
                    )
                }
            }

            // Quick Guide + URL Input
            Text(
                text = "In YouTube Music, set your playlist to Unlisted → Share → Copy link → Paste below.",
                style = MaterialTheme.typography.labelSmall,
                color = LiquidColors.TextSecondary
            )

            OutlinedTextField(
                value = urlInput,
                onValueChange = { urlInput = it },
                singleLine = true,
                label = { Text("YouTube / YT Music Playlist Link") },
                placeholder = { Text("https://music.youtube.com/playlist?list=PL…") },
                leadingIcon = { Icon(Icons.Rounded.Link, null, tint = accentColor) },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = Color(0x33FFFFFF),
                    focusedTextColor = LiquidColors.TextPrimary,
                    unfocusedTextColor = LiquidColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = customNameInput,
                onValueChange = { customNameInput = it },
                singleLine = true,
                label = { Text("Playlist Name (optional — auto-detected)") },
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = Color(0x33FFFFFF),
                    focusedTextColor = LiquidColors.TextPrimary,
                    unfocusedTextColor = LiquidColors.TextPrimary
                ),
                modifier = Modifier.fillMaxWidth()
            )

            // Import CTA Button
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (urlInput.isNotBlank() && !importing) accentColor else accentColor.copy(alpha = 0.35f))
                    .clickable(enabled = urlInput.isNotBlank() && !importing) {
                        importOne(urlInput, customNameInput.takeIf { it.isNotBlank() })
                    }
                    .padding(vertical = 13.dp),
                contentAlignment = Alignment.Center
            ) {
                if (importing) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text(
                            text = "Importing playlist tracks…",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.PlaylistAdd, null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text(
                            text = "Import Playlist to Music Gallery",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color.White
                        )
                    }
                }
            }

            statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF10B981)
                )
            }
            errorMessage?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFEF4444)
                )
            }

            // Linked Playlists List + Re-Sync All
            if (linkedPlaylists.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Linked Playlists (${linkedPlaylists.size})",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
                    )
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(accentColor.copy(alpha = 0.18f))
                            .clickable(enabled = !syncingAll) { resyncAll() }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (syncingAll) {
                            CircularProgressIndicator(color = accentColor, modifier = Modifier.size(13.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Sync, null, tint = accentColor, modifier = Modifier.size(14.dp))
                        }
                        Text(
                            text = if (syncingAll) "Syncing…" else "Re-Sync All",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accentColor
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 210.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(linkedPlaylists, key = { it.playlistId }) { rec ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(Color.White.copy(alpha = 0.06f))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = rec.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${rec.trackCount} songs · Local playlist linked",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                            if (syncingId == rec.playlistId) {
                                CircularProgressIndicator(
                                    color = accentColor,
                                    modifier = Modifier.size(18.dp),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                IconButton(
                                    onClick = { resyncRecord(rec) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Refresh, "Re-sync", tint = accentColor, modifier = Modifier.size(18.dp))
                                }
                            }
                            Spacer(Modifier.width(2.dp))
                            IconButton(
                                onClick = {
                                    linkedPlaylists = SavedYtPlaylistLinksStore.remove(context, rec.playlistId)
                                },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, "Unlink", tint = LiquidColors.TextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }

            // Clean Sandbox Shield & Privacy Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .clickable {
                            onClearSandboxData()
                            Toast.makeText(context, "Sandbox cache & cookies cleared", Toast.LENGTH_SHORT).show()
                        }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.Rounded.Shield, null, tint = Color(0xFF10B981), modifier = Modifier.size(16.dp))
                    Text(
                        text = "Wipe Sandbox",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.07f))
                        .clickable {
                            onDismiss()
                            onOpenPlaybackRecovery()
                        }
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                ) {
                    Icon(Icons.Rounded.Refresh, null, tint = Color(0xFF0EA5E9), modifier = Modifier.size(16.dp))
                    Text(
                        text = "Playback Check",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
