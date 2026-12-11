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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import com.prathyushin.musicgallery.data.MonthlyRecap
import com.prathyushin.musicgallery.data.StreaksAndBadges
import com.prathyushin.musicgallery.data.YearlyWrapData
import java.text.DateFormatSymbols
import java.util.Locale
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.model.ListeningStats
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.EmptyLibraryState
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.TrackArtwork

@Composable
fun StatsScreen(
    stats: ListeningStats,
    monthlyRecap: MonthlyRecap = MonthlyRecap(),
    availableMonths: List<Pair<Int, Int>> = emptyList(),
    selectedMonth: Pair<Int, Int> = 2026 to 12,
    onSelectMonth: (Int, Int) -> Unit = { _, _ -> },
    yearlyWrap: YearlyWrapData = YearlyWrapData(),
    streaksAndBadges: StreaksAndBadges = StreaksAndBadges(),
    onOpenYearlyWrap: () -> Unit = {},
    onOpenCrateRush: (() -> Unit)? = null,
    onExportTasteCard: (() -> Unit)? = null,
    onImportFriendTasteCard: (() -> Unit)? = null,
    blendSummaryText: String? = null,
    allTracks: List<Track>,
    accentColor: Color,
    onPlayTracks: (List<Track>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 165.dp)
    ) {
        item {
            YearlyWrapHeroCard(
                wrap = yearlyWrap,
                accentColor = accentColor,
                onClick = onOpenYearlyWrap
            )
        }

        item {
            StreaksAndBadgesCard(
                data = streaksAndBadges,
                accentColor = accentColor
            )
        }

        if (onOpenCrateRush != null || onExportTasteCard != null) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (onOpenCrateRush != null) {
                        LiquidGlassContainer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(onClick = onOpenCrateRush),
                            shape = RoundedCornerShape(22.dp),
                            tint = accentColor.copy(alpha = 0.14f),
                            opticalRefraction = true
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = "CRATE RUSH · 60S TRIVIA",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                                        color = accentColor
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = "Name That Track Challenge",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = LiquidColors.TextPrimary
                                    )
                                    Text(
                                        text = "Test your ear on your own local library",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = LiquidColors.TextSecondary
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(accentColor)
                                        .padding(horizontal = 14.dp, vertical = 8.dp)
                                ) {
                                    Text("Play", color = Color.Black, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    if (onExportTasteCard != null && onImportFriendTasteCard != null) {
                        LiquidGlassContainer(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(22.dp)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "OFFLINE TASTE BLEND (P2P)",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp),
                                    color = accentColor
                                )
                                Text(
                                    text = blendSummaryText ?: "Share your Taste Card JSON and import a friend's to compute Taste Match % & generate a shared Blend mix offline.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = LiquidColors.TextSecondary
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(Color.White.copy(alpha = 0.10f))
                                            .clickable(onClick = onExportTasteCard)
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Export My Card", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(CircleShape)
                                            .background(accentColor)
                                            .clickable(onClick = onImportFriendTasteCard)
                                            .padding(vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text("Blend With Friend", color = Color.Black, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            MonthlyRecapSection(
                recap = monthlyRecap,
                availableMonths = availableMonths,
                selectedMonth = selectedMonth,
                onSelectMonth = onSelectMonth,
                accentColor = accentColor,
                onPlayTracks = onPlayTracks
            )
        }
        item {
            Text(
                text = "LAST WEEK",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.2.sp),
                color = LiquidColors.TextSecondary
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StatMetricCard(
                    value = stats.minutesPlayed.toString(),
                    label = "min played",
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    value = stats.uniqueArtistsPlayed.toString(),
                    label = "artists played",
                    modifier = Modifier.weight(1f)
                )
                StatMetricCard(
                    value = stats.tracksPlayed.toString(),
                    label = "tracks played",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (stats.tracksPlayed == 0) {
            item {
                EmptyLibraryState(
                    title = "No listening stats yet",
                    subtitle = "Play songs from your library and your weekly top artists & repeats will appear here."
                )
            }
        } else {
            if (stats.topArtists.isNotEmpty()) {
                item {
                    Text(
                        text = "top artists",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                        color = LiquidColors.AuraViolet.copy(alpha = 0.88f)
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        itemsIndexed(stats.topArtists) { index, item ->
                            val sampleTrack = allTracks.firstOrNull {
                                it.artist.equals(item.artist, ignoreCase = true)
                            }
                            Column(
                                modifier = Modifier
                                    .width(114.dp)
                                    .clickable {
                                        val artistTracks = allTracks.filter {
                                            it.artist.equals(item.artist, ignoreCase = true)
                                        }
                                        if (artistTracks.isNotEmpty()) onPlayTracks(artistTracks, 0)
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(Modifier.size(112.dp)) {
                                    TrackArtwork(
                                        track = sampleTrack,
                                        size = 112.dp,
                                        cornerRadius = 56.dp,
                                        modifier = Modifier.clip(CircleShape)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(LiquidColors.AuraViolet),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${index + 1}",
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelLarge
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = item.artist.uppercase(),
                                    color = LiquidColors.TextPrimary,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            if (stats.onRepeat.isNotEmpty()) {
                item {
                    Text(
                        text = "on repeat",
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Black),
                        color = LiquidColors.CrimsonGlow.copy(alpha = 0.90f)
                    )
                    Spacer(Modifier.height(12.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        itemsIndexed(stats.onRepeat) { idx, item ->
                            Column(
                                modifier = Modifier
                                    .width(122.dp)
                                    .clickable {
                                        val repeatQueue = stats.onRepeat.map { it.track }
                                        onPlayTracks(repeatQueue, idx)
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                TrackArtwork(
                                    track = item.track,
                                    size = 122.dp,
                                    cornerRadius = 18.dp
                                )
                                Spacer(Modifier.height(8.dp))
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(LiquidColors.CrimsonGlow.copy(alpha = 0.22f))
                                        .padding(horizontal = 10.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "${item.playCount} times",
                                        color = accentColor,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = item.track.title,
                                    color = LiquidColors.TextPrimary,
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = item.track.artist,
                                    color = LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMetricCard(
    value: String,
    label: String,
    modifier: Modifier = Modifier
) {
    LiquidGlassContainer(
        modifier = modifier.height(92.dp),
        shape = RoundedCornerShape(22.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                color = LiquidColors.TextPrimary,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = LiquidColors.TextSecondary,
                maxLines = 1
            )
        }
    }
}


@Composable
private fun YearlyWrapHeroCard(
    wrap: YearlyWrapData,
    accentColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        accentColor.copy(alpha = 0.34f),
                        LiquidColors.AuraViolet.copy(alpha = 0.28f),
                        Color(0xFF13131C)
                    )
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(26.dp))
            .clickable(onClick = onClick)
            .padding(20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, tint = accentColor, modifier = Modifier.size(16.dp))
                    Text(
                        text = "${wrap.year} YEARLY WRAP-UP",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold),
                        color = accentColor
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Your Year in Sound",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Black),
                    color = Color.White
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (wrap.tracksPlayed > 0) {
                        "${wrap.minutesPlayed} min · ${wrap.uniqueArtists} artists · ${wrap.activeDays} days"
                    } else {
                        "Interactive story recap, top mix & shareable poster"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = LiquidColors.TextSecondary
                )
            }
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(Color.White)
                    .padding(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text("Open", color = Color.Black, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun MonthlyRecapSection(
    recap: MonthlyRecap,
    availableMonths: List<Pair<Int, Int>>,
    selectedMonth: Pair<Int, Int>,
    onSelectMonth: (Int, Int) -> Unit,
    accentColor: Color,
    onPlayTracks: (List<Track>, Int) -> Unit
) {
    val shortMonths = DateFormatSymbols(Locale.getDefault()).shortMonths
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MONTHLY RECAP",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 2.2.sp),
                color = LiquidColors.TextSecondary
            )
            if (recap.topTracks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.18f))
                        .clickable { onPlayTracks(recap.topTracks.map { it.track }, 0) }
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = accentColor, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play Mix", color = accentColor, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                }
            }
        }

        if (availableMonths.size > 1) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(availableMonths) { _, pair ->
                    val (yr, mo) = pair
                    val name = shortMonths.getOrNull(mo - 1).orEmpty().ifBlank { "M$mo" }
                    FilterChip(
                        selected = pair == selectedMonth,
                        onClick = { onSelectMonth(yr, mo) },
                        label = { Text("$name $yr") }
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatMetricCard(recap.minutesPlayed.toString(), "min in ${recap.monthLabel.substringBefore(' ')}", Modifier.weight(1f))
            StatMetricCard(recap.activeDays.toString(), "active days", Modifier.weight(1f))
            StatMetricCard(recap.uniqueArtists.toString(), "artists", Modifier.weight(1f))
        }

        val topTrack = recap.topTracks.firstOrNull()
        if (topTrack != null) {
            LiquidGlassContainer(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onPlayTracks(recap.topTracks.map { it.track }, 0) },
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TrackArtwork(track = topTrack.track, size = 54.dp, cornerRadius = 14.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "#1 THIS MONTH · ${topTrack.playCount} PLAYS",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = accentColor
                        )
                        Text(
                            text = topTrack.track.title,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = LiquidColors.TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = topTrack.track.artist,
                            style = MaterialTheme.typography.bodySmall,
                            color = LiquidColors.TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        if (recap.topArtists.isNotEmpty()) {
            LiquidGlassContainer(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "TOP ARTISTS · ${recap.monthLabel.uppercase()}",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextSecondary
                    )
                    recap.topArtists.take(3).forEachIndexed { i, artist ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("${i + 1}. ${artist.artist}", color = LiquidColors.TextPrimary, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            Text("${artist.playCount}x", color = accentColor, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun StreaksAndBadgesCard(
    data: StreaksAndBadges,
    accentColor: Color
) {
    LiquidGlassContainer(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp)
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = accentColor, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "STREAKS & BADGES",
                        style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold),
                        color = accentColor
                    )
                }
                Text(
                    text = "${data.currentStreakDays}d streak · Best ${data.longestStreakDays}d",
                    style = MaterialTheme.typography.labelMedium,
                    color = LiquidColors.TextSecondary
                )
            }

            if (data.badges.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    itemsIndexed(data.badges) { _, badge ->
                        val bg = if (badge.unlocked) accentColor.copy(alpha = 0.16f) else Color.White.copy(alpha = 0.05f)
                        val borderCol = if (badge.unlocked) accentColor.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.10f)
                        Column(
                            modifier = Modifier
                                .width(138.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(bg)
                                .border(1.dp, borderCol, RoundedCornerShape(18.dp))
                                .padding(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Verified,
                                contentDescription = null,
                                tint = if (badge.unlocked) accentColor else LiquidColors.TextSecondary.copy(alpha = 0.4f),
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = badge.title,
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                color = if (badge.unlocked) LiquidColors.TextPrimary else LiquidColors.TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = badge.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = LiquidColors.TextSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
