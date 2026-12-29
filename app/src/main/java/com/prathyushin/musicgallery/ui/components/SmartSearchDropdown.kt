package com.prathyushin.musicgallery.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.prathyushin.musicgallery.data.SmartSearchResult
import com.prathyushin.musicgallery.data.SmartSearchSuggestion
import com.prathyushin.musicgallery.data.SuggestionKind
import com.prathyushin.musicgallery.ui.LiquidColors

/**
 * Google-style vertical autocomplete & typo-correction dropdown card rendered directly
 * beneath any search bar (Explore, Global Search, Podcasts, Albums, Playlists).
 */
@Composable
fun SmartSearchDropdown(
    result: SmartSearchResult,
    accentColor: Color,
    onSelectSuggestion: (String) -> Unit,
    onFillQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxSuggestions: Int = 4,
    onDismiss: (() -> Unit)? = null
) {
    val items = result.suggestions
    if (items.isEmpty() && result.didYouMean.isNullOrBlank()) return

    val cardBg = if (LiquidColors.isLightMode) Color(0xF5FFFFFF) else Color(0xF212161E)
    val borderCol = if (LiquidColors.isLightMode) Color(0x220F172A) else Color.White.copy(alpha = 0.12f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cardBg)
            .border(0.8.dp, borderCol, RoundedCornerShape(16.dp))
            .padding(vertical = 2.dp)
    ) {
        if (onDismiss != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 14.dp, end = 10.dp, top = 4.dp, bottom = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Suggestions",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = LiquidColors.TextSecondary.copy(alpha = 0.75f)
                )
                Text(
                    text = "Hide",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = accentColor,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onDismiss)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            HorizontalDivider(color = borderCol.copy(alpha = 0.45f), thickness = 0.5.dp)
        }
        val didYouMean = result.didYouMean
        if (!didYouMean.isNullOrBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectSuggestion(didYouMean) }
                    .background(accentColor.copy(alpha = 0.10f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoFixHigh,
                    contentDescription = "Did you mean",
                    tint = accentColor,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = LiquidColors.TextSecondary)) {
                            append("Did you mean: ")
                        }
                        withStyle(SpanStyle(color = accentColor, fontWeight = FontWeight.Bold)) {
                            append(didYouMean)
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            if (items.isNotEmpty()) {
                HorizontalDivider(color = borderCol, thickness = 0.5.dp)
            }
        }

        val filtered = items.filterNot {
            it.isCorrection && it.text.equals(didYouMean, ignoreCase = true)
        }.take(maxSuggestions.coerceAtLeast(1))
        filtered.forEachIndexed { idx, suggestion ->
            SmartSearchSuggestionRow(
                query = result.originalQuery,
                suggestion = suggestion,
                accentColor = accentColor,
                onSelect = { onSelectSuggestion(suggestion.text) },
                onFill = { onFillQuery(suggestion.text) }
            )
            if (idx < filtered.lastIndex) {
                HorizontalDivider(
                    color = borderCol.copy(alpha = 0.5f),
                    thickness = 0.5.dp,
                    modifier = Modifier.padding(horizontal = 14.dp)
                )
            }
        }
    }
}

@Composable
private fun SmartSearchSuggestionRow(
    query: String,
    suggestion: SmartSearchSuggestion,
    accentColor: Color,
    onSelect: () -> Unit,
    onFill: () -> Unit
) {
    val leadingIcon = when (suggestion.kind) {
        SuggestionKind.DID_YOU_MEAN -> Icons.Rounded.AutoFixHigh
        SuggestionKind.RECENT -> Icons.Rounded.History
        SuggestionKind.LOCAL_TRACK -> Icons.Rounded.MusicNote
        SuggestionKind.LOCAL_ALBUM -> Icons.Rounded.Album
        SuggestionKind.LOCAL_ARTIST -> Icons.Rounded.Person
        SuggestionKind.LOCAL_PLAYLIST -> Icons.Rounded.QueueMusic
        SuggestionKind.PODCAST -> Icons.Rounded.Podcasts
        SuggestionKind.LIVE_AUTOCOMPLETE -> Icons.Rounded.Search
    }

    val styledLabel = buildAnnotatedString {
        val text = suggestion.text
        val q = query.trim()
        val matchIdx = if (q.isNotBlank()) text.indexOf(q, ignoreCase = true) else -1
        if (matchIdx >= 0) {
            if (matchIdx > 0) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = LiquidColors.TextPrimary)) {
                    append(text.substring(0, matchIdx))
                }
            }
            withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = LiquidColors.TextSecondary)) {
                append(text.substring(matchIdx, (matchIdx + q.length).coerceAtMost(text.length)))
            }
            val endIdx = (matchIdx + q.length).coerceAtMost(text.length)
            if (endIdx < text.length) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = LiquidColors.TextPrimary)) {
                    append(text.substring(endIdx))
                }
            }
        } else {
            withStyle(
                SpanStyle(
                    fontWeight = FontWeight.SemiBold,
                    color = if (suggestion.isCorrection) accentColor else LiquidColors.TextPrimary
                )
            ) {
                append(text)
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = leadingIcon,
            contentDescription = null,
            tint = if (suggestion.isCorrection) accentColor else LiquidColors.TextSecondary,
            modifier = Modifier.size(18.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = styledLabel,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!suggestion.subtitle.isNullOrBlank()) {
                Text(
                    text = suggestion.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = LiquidColors.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        IconButton(
            onClick = onFill,
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.NorthWest,
                contentDescription = "Insert into search bar",
                tint = LiquidColors.TextSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
