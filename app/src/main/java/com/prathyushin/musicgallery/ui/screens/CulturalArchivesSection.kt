package com.prathyushin.musicgallery.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import com.prathyushin.musicgallery.data.CulturalArchivesEngine
import com.prathyushin.musicgallery.data.HeritageRecording
import com.prathyushin.musicgallery.data.LinerNoteSummary
import com.prathyushin.musicgallery.data.SheetMusicScore
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.motion.tactilePress
import com.prathyushin.musicgallery.ui.typography.LocalMusicGalleryType
import kotlinx.coroutines.launch

/**
 * Interactive Cultural Archives & Liner Notes shelf inside Open Music:
 * - Wikipedia REST v1 Digital Liner Notes (Artists, Composers, Ragas)
 * - Library of Congress National Jukebox (Pre-1923 Public Domain Acoustic Era)
 * - IMSLP / Petrucci Music Library Classical Sheet Music lookup
 */
@Composable
fun CulturalArchivesSection(
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val typeTokens = LocalMusicGalleryType.current
    val dividerColor = if (LiquidColors.isLightMode) Color(0x160F172A) else Color(0x18FFFFFF)
    val surfaceColor = if (LiquidColors.isLightMode) Color(0xFFF3F6FA) else Color(0xFF0A1622)

    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var linerNote by remember { mutableStateOf<LinerNoteSummary?>(null) }
    var scores by remember { mutableStateOf<List<SheetMusicScore>>(emptyList()) }
    var heritage by remember { mutableStateOf<List<HeritageRecording>>(emptyList()) }
    var statusMsg by remember { mutableStateOf("Search an artist, composer, raga, or classical piece") }

    fun openExternalUrl(url: String) {
        if (!url.startsWith("https://")) return
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(surfaceColor)
            .border(1.dp, dividerColor, RoundedCornerShape(20.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Cultural Archives & Liner Notes",
            style = typeTokens.sectionHeading,
            color = LiquidColors.TextPrimary
        )
        Text(
            text = "Wikipedia liner notes, Library of Congress pre-1923 National Jukebox, and IMSLP sheet music — zero keys required.",
            style = typeTokens.albumMeta,
            color = LiquidColors.TextSecondary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = { Text("e.g. Beethoven, Carnatic, Debussy") },
                modifier = Modifier.weight(1f)
            )
            Button(
                enabled = !loading && query.isNotBlank(),
                onClick = {
                    val q = query.trim()
                    loading = true
                    statusMsg = "Searching Wikipedia, National Jukebox & IMSLP…"
                    scope.launch {
                        linerNote = CulturalArchivesEngine.fetchWikipediaLinerNotes(q)
                        scores = CulturalArchivesEngine.searchImslpScores(q)
                        heritage = CulturalArchivesEngine.searchNationalJukebox(q, publicDomainOnly = true)
                        loading = false
                        statusMsg = if (linerNote == null && scores.isEmpty() && heritage.isEmpty()) {
                            "No archival entries matched \"$q\"."
                        } else {
                            "Found ${if (linerNote != null) "liner notes" else "0 notes"} · ${scores.size} scores · ${heritage.size} pre-1923 recordings"
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = accentColor,
                    contentColor = LiquidColors.contentOnAccent(accentColor)
                )
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.height(16.dp),
                        strokeWidth = 2.dp,
                        color = LiquidColors.contentOnAccent(accentColor)
                    )
                } else {
                    Text("Explore", style = typeTokens.buttonLabel)
                }
            }
        }

        Text(
            text = statusMsg,
            style = typeTokens.albumMeta,
            color = LiquidColors.TextSecondary
        )

        linerNote?.let { note ->
            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .tactilePress(pressedScale = 0.98f) { openExternalUrl(note.canonicalUrl) },
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    text = "Digital Liner Notes · Wikipedia",
                    style = typeTokens.audioSpecLabel,
                    color = accentColor
                )
                Text(
                    text = note.title,
                    style = typeTokens.trackTitleRow,
                    color = LiquidColors.TextPrimary
                )
                if (note.subtitle.isNotBlank()) {
                    Text(
                        text = note.subtitle,
                        style = typeTokens.albumMeta,
                        color = LiquidColors.TextSecondary
                    )
                }
                Text(
                    text = note.extract,
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextPrimary.copy(alpha = 0.9f),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (scores.isNotEmpty()) {
            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
            Text(
                text = "Classical Sheet Music · IMSLP",
                style = typeTokens.audioSpecLabel,
                color = accentColor
            )
            scores.take(3).forEach { score ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactilePress(pressedScale = 0.98f) { openExternalUrl(score.url) }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = score.title,
                        style = typeTokens.trackTitleRow.copy(fontWeight = FontWeight.Medium),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "View Score",
                        style = typeTokens.buttonLabel,
                        color = accentColor
                    )
                }
            }
        }

        if (heritage.isNotEmpty()) {
            HorizontalDivider(thickness = 0.5.dp, color = dividerColor)
            Text(
                text = "Pre-1923 Public Domain · Library of Congress",
                style = typeTokens.audioSpecLabel,
                color = accentColor
            )
            heritage.take(3).forEach { rec ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .tactilePress(pressedScale = 0.98f) { openExternalUrl(rec.pageUrl) }
                        .padding(vertical = 4.dp)
                ) {
                    Text(
                        text = rec.title,
                        style = typeTokens.trackTitleRow.copy(fontWeight = FontWeight.Medium),
                        color = LiquidColors.TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${rec.contributor}${rec.year?.let { " · $it" } ?: ""} · Public Domain",
                        style = typeTokens.albumMeta,
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(Modifier.height(2.dp))
    }
}
