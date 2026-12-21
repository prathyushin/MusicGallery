package com.prathyushin.musicgallery.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.prathyushin.musicgallery.data.AccentPreset
import com.prathyushin.musicgallery.data.AppCustomization
import com.prathyushin.musicgallery.data.ExperienceMode
import com.prathyushin.musicgallery.data.ListeningFocus
import com.prathyushin.musicgallery.data.ProfileAvatarStore
import com.prathyushin.musicgallery.data.UserRegion
import com.prathyushin.musicgallery.ui.LiquidColors
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.LiquidMetaballProfileHeader
import com.prathyushin.musicgallery.ui.components.MetaballMeltMath
import com.prathyushin.musicgallery.ui.motion.tactilePress
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * Dedicated Profile screen featuring:
 * - Scroll-driven AGSL metaball melt of the user's circular avatar into a translucent
 *   accent-tinted Liquid Glass top pill.
 * - 100% private on-device profile photo picker (Android Photo Picker, app-private internal
 *   storage, EXIF stripped, zero storage permissions, never uploaded).
 * - Display name, Region, Listening Style, Theme Mode, Listening Focus, and Accent Color.
 */
@Composable
fun ProfileScreen(
    userName: String,
    userRegion: UserRegion,
    customization: AppCustomization,
    listeningFocus: ListeningFocus,
    trackCount: Int,
    albumCount: Int,
    favoriteCount: Int,
    accentColor: Color,
    onSaveProfile: (name: String, region: UserRegion) -> Unit,
    onSelectExperienceMode: (ExperienceMode) -> Unit,
    onToggleLightMode: (Boolean) -> Unit,
    onSelectListeningFocus: (ListeningFocus) -> Unit,
    onSelectAccentPreset: (AccentPreset) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val listState = rememberLazyListState()

    var draftName by remember(userName) { mutableStateOf(userName) }
    var draftRegion by remember(userRegion) { mutableStateOf(userRegion) }
    var avatarBitmap by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(Unit) {
        avatarBitmap = ProfileAvatarStore.loadAvatarBitmap(context)
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = ProfileAvatarStore.saveAvatarFromUri(context, uri)
                if (saved != null) {
                    avatarBitmap = saved
                }
            }
        }
    }

    fun launchPrivatePhotoPicker() {
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val maxCollapsePx = with(density) { 148.dp.toPx() }

    val meltProgress by remember(maxCollapsePx) {
        derivedStateOf {
            val rawScrollPx = if (listState.firstVisibleItemIndex == 0) {
                listState.firstVisibleItemScrollOffset.toFloat()
            } else {
                maxCollapsePx
            }
            MetaballMeltMath.collapseProgress(rawScrollPx, maxCollapsePx)
        }
    }

    // Snap cleanly to fully expanded (0f) or fully melted (1f) when user releases mid-melt
    LaunchedEffect(listState, maxCollapsePx) {
        snapshotFlow { listState.isScrollInProgress }
            .distinctUntilChanged()
            .filter { inProgress -> !inProgress }
            .collect {
                if (listState.firstVisibleItemIndex == 0) {
                    val offset = listState.firstVisibleItemScrollOffset.toFloat()
                    if (offset > 6f && offset < maxCollapsePx - 6f) {
                        val target = MetaballMeltMath.snapTarget(
                            MetaballMeltMath.collapseProgress(offset, maxCollapsePx)
                        )
                        if (target >= 0.5f) {
                            listState.animateScrollToItem(0, maxCollapsePx.toInt())
                        } else {
                            listState.animateScrollToItem(0, 0)
                        }
                    }
                }
            }
    }

    val readableAccent = LiquidColors.readableAccent(accentColor)
    val onAccent = LiquidColors.contentOnAccent(accentColor)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (LiquidColors.isLightMode) 0.14f else 0.18f),
                        LiquidColors.Background,
                        LiquidColors.Background
                    )
                )
            )
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(
                top = topInset + 168.dp,
                bottom = 44.dp,
                start = 20.dp,
                end = 20.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Identity & Private Photo Action Row
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = draftName.trim().ifBlank { "Music Listener" },
                        style = MaterialTheme.typography.headlineSmall.copy(
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp
                        ),
                        color = LiquidColors.TextPrimary,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${draftRegion.label} · ${customization.experienceMode.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = LiquidColors.TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(12.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.18f))
                                .border(1.dp, accentColor.copy(alpha = 0.50f), CircleShape)
                                .tactilePress(pressedScale = 0.96f, onClick = ::launchPrivatePhotoPicker)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PhotoLibrary,
                                contentDescription = null,
                                tint = readableAccent,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (avatarBitmap != null) "Change Photo" else "Set Profile Photo",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = LiquidColors.TextPrimary,
                                maxLines = 1
                            )
                        }

                        if (avatarBitmap != null) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(LiquidColors.SurfaceElevated)
                                    .border(1.dp, LiquidColors.GlassBorder, CircleShape)
                                    .tactilePress(pressedScale = 0.96f) {
                                        scope.launch {
                                            ProfileAvatarStore.clearAvatar(context)
                                            avatarBitmap = null
                                        }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Remove profile photo",
                                    tint = LiquidColors.TextSecondary,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Remove",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = LiquidColors.TextSecondary.copy(alpha = 0.78f),
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = "100% private · Stored only on this device · EXIF stripped",
                            style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                            color = LiquidColors.TextSecondary.copy(alpha = 0.78f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Library Snapshot Metrics
            item {
                LiquidGlassContainer(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        ProfileStatPill("Songs", trackCount.toString(), readableAccent)
                        ProfileStatPill("Albums", albumCount.toString(), readableAccent)
                        ProfileStatPill("Liked", favoriteCount.toString(), readableAccent)
                    }
                }
            }

            // Display Name & Region
            item {
                LiquidGlassContainer(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Identity & Region",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp
                            ),
                            color = readableAccent
                        )
                        OutlinedTextField(
                            value = draftName,
                            onValueChange = {
                                draftName = it
                                onSaveProfile(it.trim(), draftRegion)
                            },
                            singleLine = true,
                            label = { Text("Your name") },
                            placeholder = { Text("e.g. Pratyush", color = LiquidColors.TextMuted) },
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedTextColor = LiquidColors.TextPrimary,
                                unfocusedTextColor = LiquidColors.TextPrimary,
                                focusedBorderColor = accentColor,
                                unfocusedBorderColor = LiquidColors.GlassBorder,
                                focusedLabelColor = readableAccent,
                                unfocusedLabelColor = LiquidColors.TextSecondary,
                                cursorColor = accentColor
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            UserRegion.entries.forEach { regionOpt ->
                                val selected = draftRegion == regionOpt
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) accentColor.copy(alpha = 0.18f)
                                            else LiquidColors.SurfaceElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) accentColor else LiquidColors.GlassBorder,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable {
                                            draftRegion = regionOpt
                                            onSaveProfile(draftName.trim(), regionOpt)
                                        }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = regionOpt.label,
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = LiquidColors.TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = regionOpt.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LiquidColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Listening Experience Mode
            item {
                LiquidGlassContainer(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "How You Listen",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp
                            ),
                            color = readableAccent
                        )
                        val radioColors = RadioButtonDefaults.colors(
                            selectedColor = accentColor,
                            unselectedColor = LiquidColors.TextSecondary
                        )
                        ExperienceMode.entries.forEach { modeOpt ->
                            val selected = customization.experienceMode == modeOpt
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        if (selected) accentColor.copy(alpha = 0.14f)
                                        else LiquidColors.SurfaceElevated
                                    )
                                    .border(
                                        1.dp,
                                        if (selected) accentColor else LiquidColors.GlassBorder,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .clickable { onSelectExperienceMode(modeOpt) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = selected,
                                    onClick = { onSelectExperienceMode(modeOpt) },
                                    colors = radioColors
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = modeOpt.label,
                                        color = LiquidColors.TextPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = modeOpt.subtitle,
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

            // Theme Mode, Listening Focus & Accent Color
            item {
                LiquidGlassContainer(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Theme & Accent",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp
                            ),
                            color = readableAccent
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(false to "Dark", true to "Light").forEach { (lightOpt, label) ->
                                val selected = customization.isLightMode == lightOpt
                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(
                                            if (selected) accentColor.copy(alpha = 0.18f)
                                            else LiquidColors.SurfaceElevated
                                        )
                                        .border(
                                            1.dp,
                                            if (selected) accentColor else LiquidColors.GlassBorder,
                                            RoundedCornerShape(14.dp)
                                        )
                                        .clickable { onToggleLightMode(lightOpt) }
                                        .padding(horizontal = 10.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = if (lightOpt) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                        contentDescription = label,
                                        tint = if (selected) readableAccent else LiquidColors.TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = LiquidColors.TextPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ListeningFocus.entries.forEach { focusOpt ->
                                val sel = listeningFocus == focusOpt
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (sel) accentColor else LiquidColors.SurfaceElevated)
                                        .clickable { onSelectListeningFocus(focusOpt) }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = focusOpt.shortLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (sel) onAccent else LiquidColors.TextPrimary,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(AccentPreset.entries) { preset ->
                                val sel = customization.accentPreset == preset
                                val swatch = preset.color ?: accentColor
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(swatch)
                                        .border(
                                            width = if (sel) 2.5.dp else 1.dp,
                                            color = if (sel) LiquidColors.TextPrimary else LiquidColors.GlassBorder,
                                            shape = CircleShape
                                        )
                                        .clickable { onSelectAccentPreset(preset) }
                                )
                            }
                        }
                    }
                }
            }
        }

        // Floating AGSL Metaball Header pinned at the top edge
        LiquidMetaballProfileHeader(
            progress = meltProgress,
            avatarBitmap = avatarBitmap,
            displayName = draftName,
            accentColor = accentColor,
            topInsetPadding = topInset,
            onAvatarClick = ::launchPrivatePhotoPicker,
            modifier = Modifier.align(Alignment.TopCenter)
        )

        // Tactile Back Button aligned neatly beside the top Liquid Glass pill
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(top = topInset + 4.dp, start = 16.dp)
                .size(38.dp)
                .clip(CircleShape)
                .background(LiquidColors.SurfaceElevated.copy(alpha = 0.78f))
                .border(1.dp, LiquidColors.GlassBorder, CircleShape)
                .tactilePress(pressedScale = 0.92f, onClick = onBack),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "Back",
                tint = LiquidColors.TextPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ProfileStatPill(label: String, value: String, accentColor: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(
                fontWeight = FontWeight.Bold,
                fontFeatureSettings = "tnum"
            ),
            color = accentColor
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = LiquidColors.TextSecondary
        )
    }
}
