package com.prathyushin.musicgallery.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.AudioInspector
import com.prathyushin.musicgallery.data.AudioTechnicalInfo
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun TrackInfoAndEditorSheet(
    track: Track,
    accentColor: Color,
    onSaveMetadata: (title: String, artist: String, album: String, year: Int) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var techInfo by remember(track.id) { mutableStateOf<AudioTechnicalInfo?>(null) }
    var title by remember(track.id) { mutableStateOf(track.title) }
    var artist by remember(track.id) { mutableStateOf(track.artist) }
    var album by remember(track.id) { mutableStateOf(track.album) }
    var yearText by remember(track.id) { mutableStateOf(if (track.year > 0) track.year.toString() else "") }

    LaunchedEffect(track.id) {
        techInfo = withContext(Dispatchers.IO) { AudioInspector.inspect(context, track) }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Audio Inspector & Tag Editor",
            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
            color = LiquidColors.TextPrimary
        )

        techInfo?.let { info ->
            LiquidGlassContainer(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp)
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InfoRow("Codec", info.codec)
                    InfoRow(
                        "Bitrate",
                        if (info.bitrateKbps > 0) "${info.bitrateKbps} kbps" else "Variable / Unknown"
                    )
                    InfoRow(
                        "Sample Rate",
                        if (info.sampleRateHz > 0) "%.1f kHz".format(info.sampleRateHz / 1000f) else "Unknown"
                    )
                    InfoRow(
                        "Channels",
                        when (info.channels) {
                            1 -> "Mono"
                            2 -> "Stereo"
                            else -> if (info.channels > 0) "${info.channels} ch" else "Unknown"
                        }
                    )
                    if (info.fileSizeBytes > 0L) {
                        InfoRow("File Size", "%.2f MB".format(info.fileSizeBytes / (1024f * 1024f)))
                    }
                    if (info.filePath.isNotBlank()) {
                        InfoRow("Path", info.filePath)
                    }
                }
            }
        }

        Text(
            text = "Edit Metadata",
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = LiquidColors.TextPrimary
        )

        OutlinedTextField(
            value = title,
            onValueChange = { title = it },
            label = { Text("Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = artist,
            onValueChange = { artist = it },
            label = { Text("Artist") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = album,
            onValueChange = { album = it },
            label = { Text("Album") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = yearText,
            onValueChange = { yearText = it.filter(Char::isDigit).take(4) },
            label = { Text("Year") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )

        Button(
            onClick = {
                onSaveMetadata(title, artist, album, yearText.toIntOrNull() ?: 0)
                onDismiss()
            },
            colors = ButtonDefaults.buttonColors(
                containerColor = accentColor,
                contentColor = LiquidColors.Background
            ),
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            Text("Save Metadata", fontWeight = FontWeight.Bold)
        }

        Spacer(Modifier.height(14.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = LiquidColors.TextSecondary, style = MaterialTheme.typography.labelMedium)
        Text(
            text = value,
            color = LiquidColors.TextPrimary,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 16.dp)
        )
    }
}
