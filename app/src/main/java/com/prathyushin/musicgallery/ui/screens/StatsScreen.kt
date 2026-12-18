package com.prathyushin.musicgallery.ui.screens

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import com.prathyushin.musicgallery.ui.components.MusicGalleryIcons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.ListeningSessionEngine
import com.prathyushin.musicgallery.data.MonthlyRecap
import com.prathyushin.musicgallery.data.StreaksAndBadges
import com.prathyushin.musicgallery.data.YearlyWrapData
import com.prathyushin.musicgallery.model.ListeningStats
import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.EmptyLibraryState
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.TrackArtwork
import java.text.DateFormatSymbols
import java.util.Locale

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
    weeklyGoalMinutes: Int = ListeningSessionEngine.DEFAULT_WEEKLY_GOAL_MINUTES,
    completedSessionsCount: Int = 0,
    onUpdateWeeklyGoalMinutes: (Int) -> Unit = {},
    onShowSessionSummary: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val labelAccent = LiquidColors.readableAccent(accentColor)
    val onAccentColor = LiquidColors.contentOnAccent(accentColor)

    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 165.dp)
    ) {
        item {
            MonthlyRecapSection(
                recap = monthlyRecap,
                availableMonths = availableMonths,
                selectedMonth = selectedMonth,
                onSelectMonth = onSelectMonth,
                allTracks = allTracks,
                accentColor = accentColor,
                onPlayTracks = onPlayTracks
            )
        }

        item {
            YearlyWrapHeroCard(
                wrap = yearlyWrap,
                accentColor = accentColor,
                onClick = onOpenYearlyWrap
            )
        }

        item {
            WeeklyGoalAndOwnershipStrip(
                weeklyMinutes = stats.minutesPlayed,
                weeklyGoalMinutes = weeklyGoalMinutes,
                completedSessionsCount = completedSessionsCount,
                uniqueTracksPlayed = streaksAndBadges.uniqueTracksPlayed,
                totalLibraryTracks = allTracks.size,
                accentColor = accentColor,
                onSelectGoalMinutes = onUpdateWeeklyGoalMinutes,
                onShowSessionSummary = onShowSessionSummary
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
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp),
                                        color = labelAccent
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
                                    Text("Play", color = onAccentColor, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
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
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold, letterSpacing = 0.2.sp),
                                    color = labelAccent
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
                                            .background(LiquidColors.GlassBorder)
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
                                        Text("Blend With Friend", color = onAccentColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                text = "LAST WEEK",
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.2.sp),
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
            if (stats.onRepeat.isNotEmpty()) {
                item {
                    Text(
                        text = "On Repeat",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = LiquidColors.TextPrimary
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
                                        .background(accentColor.copy(alpha = 0.16f))
                                        .padding(horizontal = 10.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        text = "${item.playCount} plays",
                                        color = labelAccent,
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
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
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
                    Icon(MusicGalleryIcons.ListeningInsights, null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text(
                        text = "${wrap.year} YEARLY WRAP-UP",
                        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.2.sp, fontWeight = FontWeight.Bold),
                        color = Color.White.copy(alpha = 0.90f)
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Your Year in Sound",
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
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
                    color = Color.White.copy(alpha = 0.78f)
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
    allTracks: List<Track>,
    accentColor: Color,
    onPlayTracks: (List<Track>, Int) -> Unit
) {
    val shortMonths = DateFormatSymbols(Locale.getDefault()).shortMonths
    val labelAccent = LiquidColors.readableAccent(accentColor)
    val onAccentColor = LiquidColors.contentOnAccent(accentColor)
    val monthWord = recap.monthLabel.substringBefore(' ').ifBlank { "this month" }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // Music Gallery horizontal month selector pills
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "REPLAY · ${selectedMonth.first}",
                style = MaterialTheme.typography.labelMedium.copy(
                    letterSpacing = 0.2.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = labelAccent
            )
            if (recap.topTracks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.16f))
                        .clickable { onPlayTracks(recap.topTracks.map { it.track }, 0) }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, tint = labelAccent, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Play Mix", color = labelAccent, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                }
            }
        }

        if (availableMonths.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(availableMonths) { _, pair ->
                    val (yr, mo) = pair
                    val name = shortMonths.getOrNull(mo - 1).orEmpty().ifBlank { "M$mo" }
                    val selected = pair == selectedMonth
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) accentColor else LiquidColors.GlassDarkFill)
                            .border(
                                1.dp,
                                if (selected) accentColor else LiquidColors.GlassBorder,
                                CircleShape
                            )
                            .clickable { onSelectMonth(yr, mo) }
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    ) {
                        Text(
                            text = name,
                            color = if (selected) onAccentColor else LiquidColors.TextSecondary,
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                            )
                        )
                    }
                }
            }
        }

        // Bold Music Gallery listening time headline
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(color = LiquidColors.TextSecondary, fontWeight = FontWeight.Medium)) {
                    append("You listened for ")
                }
                withStyle(SpanStyle(color = LiquidColors.TextPrimary, fontWeight = FontWeight.Bold)) {
                    append("${recap.minutesPlayed} minutes")
                }
                withStyle(SpanStyle(color = LiquidColors.TextSecondary, fontWeight = FontWeight.Medium)) {
                    append(" in $monthWord.")
                }
            },
            style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 30.sp)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StatMetricCard(recap.minutesPlayed.toString(), "min · ${monthWord.take(3)}", Modifier.weight(1f))
            StatMetricCard(recap.activeDays.toString(), "active days", Modifier.weight(1f))
            StatMetricCard(recap.uniqueArtists.toString(), "artists", Modifier.weight(1f))
        }

        // Numbered Top Artists tall editorial cards (1, 2, 3...)
        if (recap.topArtists.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Your Top Artists",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(recap.topArtists.take(8)) { idx, artistStat ->
                        val sampleTrack = allTracks.firstOrNull {
                            it.artist.equals(artistStat.artist, ignoreCase = true)
                        }
                        val cardShape = RoundedCornerShape(20.dp)
                        Box(
                            modifier = Modifier
                                .width(136.dp)
                                .height(176.dp)
                                .clip(cardShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            accentColor.copy(alpha = 0.42f),
                                            Color(0xFF0E1621)
                                        )
                                    )
                                )
                                .border(1.dp, Color.White.copy(alpha = 0.16f), cardShape)
                                .clickable {
                                    val artistTracks = allTracks.filter {
                                        it.artist.equals(artistStat.artist, ignoreCase = true)
                                    }
                                    if (artistTracks.isNotEmpty()) onPlayTracks(artistTracks, 0)
                                }
                        ) {
                            TrackArtwork(
                                track = sampleTrack,
                                size = 176.dp,
                                cornerRadius = 20.dp,
                                modifier = Modifier.fillMaxSize()
                            )
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.verticalGradient(
                                            colorStops = arrayOf(
                                                0.0f to Color(0x55000000),
                                                0.45f to Color.Transparent,
                                                0.75f to Color(0xCC060C14),
                                                1.0f to Color(0xEE050A11)
                                            )
                                        )
                                    )
                            )
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.headlineMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    shadow = Shadow(
                                        color = Color.Black.copy(alpha = 0.65f),
                                        offset = Offset(0f, 2f),
                                        blurRadius = 8f
                                    )
                                ),
                                color = Color.White,
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                            Column(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = artistStat.artist,
                                    color = Color.White,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = "${artistStat.playCount} plays",
                                    color = Color.White.copy(alpha = 0.78f),
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }
        }

        // Numbered Top Songs clean list (1, 2, 3, 4...)
        if (recap.topTracks.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Your Top Songs",
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                    color = LiquidColors.TextPrimary
                )
                LiquidGlassContainer(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        recap.topTracks.take(8).forEachIndexed { idx, trackStat ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onPlayTracks(recap.topTracks.map { it.track }, idx)
                                    }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    color = if (idx == 0) labelAccent else LiquidColors.TextSecondary,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.width(24.dp),
                                    textAlign = TextAlign.Center
                                )
                                Spacer(Modifier.width(8.dp))
                                TrackArtwork(
                                    track = trackStat.track,
                                    size = 44.dp,
                                    cornerRadius = 10.dp
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = trackStat.track.title,
                                        color = LiquidColors.TextPrimary,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${trackStat.track.artist} · ${trackStat.playCount} plays",
                                        color = LiquidColors.TextSecondary,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play",
                                        tint = labelAccent,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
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
    val labelAccent = LiquidColors.readableAccent(accentColor)
    val isLight = LiquidColors.isLightMode
    val blendFill = if (isLight) Color(0x0D0F172A) else Color.White.copy(alpha = 0.045f)
    val blendBorder = if (isLight) Color(0x1A0F172A) else Color.White.copy(alpha = 0.10f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(blendFill)
            .border(0.75.dp, blendBorder, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = labelAccent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Streaks",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = LiquidColors.TextPrimary.copy(alpha = 0.90f)
                )
            }
            val graceSuffix = if (data.graceDaysRemaining > 0) " · ${data.graceDaysRemaining} grace" else ""
            Text(
                text = "${data.currentStreakDays}d · Best ${data.longestStreakDays}d$graceSuffix",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = LiquidColors.TextSecondary.copy(alpha = 0.80f)
            )
        }

        if (data.badges.isNotEmpty()) {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                itemsIndexed(data.badges) { _, badge ->
                    val pillBg = if (badge.unlocked) {
                        accentColor.copy(alpha = 0.14f)
                    } else {
                        if (isLight) Color(0x0A0F172A) else Color.White.copy(alpha = 0.04f)
                    }
                    val pillBorder = if (badge.unlocked) {
                        accentColor.copy(alpha = 0.34f)
                    } else {
                        blendBorder
                    }
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .border(0.75.dp, pillBorder, CircleShape)
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Verified,
                            contentDescription = null,
                            tint = if (badge.unlocked) labelAccent else LiquidColors.TextSecondary.copy(alpha = 0.42f),
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = badge.title,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (badge.unlocked) FontWeight.SemiBold else FontWeight.Normal
                            ),
                            color = if (badge.unlocked) LiquidColors.TextPrimary else LiquidColors.TextSecondary.copy(alpha = 0.72f),
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyGoalAndOwnershipStrip(
    weeklyMinutes: Long,
    weeklyGoalMinutes: Int,
    completedSessionsCount: Int,
    uniqueTracksPlayed: Int,
    totalLibraryTracks: Int,
    accentColor: Color,
    onSelectGoalMinutes: (Int) -> Unit,
    onShowSessionSummary: (() -> Unit)?
) {
    val labelAccent = LiquidColors.readableAccent(accentColor)
    val onAccent = LiquidColors.contentOnAccent(accentColor)
    val isLight = LiquidColors.isLightMode
    val blendFill = if (isLight) Color(0x0D0F172A) else Color.White.copy(alpha = 0.045f)
    val blendBorder = if (isLight) Color(0x1A0F172A) else Color.White.copy(alpha = 0.10f)
    val progress = ListeningSessionEngine.weeklyGoalProgress(weeklyMinutes, weeklyGoalMinutes)
    val exploredPct = ListeningSessionEngine.libraryExploredPercent(uniqueTracksPlayed, totalLibraryTracks)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(blendFill)
            .border(0.75.dp, blendBorder, RoundedCornerShape(20.dp))
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Weekly Goal · $weeklyMinutes / $weeklyGoalMinutes min",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum"
                ),
                color = LiquidColors.TextPrimary.copy(alpha = 0.92f)
            )
            Text(
                text = "${(progress * 100f).toInt()}%",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = FontWeight.Bold,
                    fontFeatureSettings = "tnum"
                ),
                color = labelAccent
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape),
            color = accentColor,
            trackColor = if (isLight) Color(0x1A0F172A) else Color.White.copy(alpha = 0.10f)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$completedSessionsCount sessions · $exploredPct% of $totalLibraryTracks owned tracks explored",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = LiquidColors.TextSecondary.copy(alpha = 0.82f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (onShowSessionSummary != null) {
                Text(
                    text = "Recap",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = labelAccent,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(onClick = onShowSessionSummary)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(120 to "2h", 180 to "3h", 300 to "5h", 600 to "10h").forEach { (mins, label) ->
                val active = weeklyGoalMinutes == mins
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(if (active) accentColor else blendFill)
                        .border(0.75.dp, if (active) accentColor else blendBorder, CircleShape)
                        .clickable { onSelectGoalMinutes(mins) }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (active) onAccent else LiquidColors.TextSecondary
                    )
                }
            }
        }
    }
}
