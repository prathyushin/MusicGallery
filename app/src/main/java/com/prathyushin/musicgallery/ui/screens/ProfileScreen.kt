package com.prathyushin.musicgallery.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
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
import com.prathyushin.musicgallery.ui.components.LiquidEclipseThemeToggle
import com.prathyushin.musicgallery.ui.components.LiquidGlassContainer
import com.prathyushin.musicgallery.ui.components.MetaballMeltMath
import com.prathyushin.musicgallery.ui.motion.tactilePress
import kotlinx.coroutines.launch

/**
 * Editorial full-bleed Profile screen:
 * - First screen viewport: full-bleed private profile photo poster with smooth vignette,
 *   centered editorial display name & library metadata, frosted 3-mode selector pill
 *   (Pure | Audiophile | Studio), frosted listener bio glass card, and a tappable
 *   "Scroll down to customize" cue.
 * - Floating top chrome: frosted `×` close button, smooth status-bar header backdrop scrim
 *   that fades in on scroll, translucent accent-tinted AGSL Liquid Glass metaball pill
 *   perfectly aligned between `×` and `•••`, and a `•••` photo menu.
 * - Below the fold: Theme switcher (`LiquidEclipseThemeToggle`), Display Name & Bio,
 *   100% private photo controls, Region, Listening Focus, and Accent Color swatches.
 */
@Composable
fun ProfileScreen(
    userName: String,
    userBio: String,
    userRegion: UserRegion,
    customization: AppCustomization,
    listeningFocus: ListeningFocus,
    trackCount: Int,
    albumCount: Int,
    favoriteCount: Int,
    accentColor: Color,
    onSaveProfile: (name: String, region: UserRegion) -> Unit,
    onSaveBio: (String) -> Unit,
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
    var draftBio by remember(userBio) { mutableStateOf(userBio) }
    var draftRegion by remember(userRegion) { mutableStateOf(userRegion) }
    var avatarBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showPhotoMenu by remember { mutableStateOf(false) }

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
    val topChromeClearanceDp = topInset + 64.dp
    val topChromeClearancePx = with(density) { topChromeClearanceDp.roundToPx() }
    val readableAccent = LiquidColors.readableAccent(accentColor)
    val onAccent = LiquidColors.contentOnAccent(accentColor)
    val isLight = LiquidColors.isLightMode

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(LiquidColors.Background)
    ) {
        val heroHeightDp = maxHeight
        val heroHeightPx = with(density) { heroHeightDp.toPx().coerceAtLeast(1f) }

        val scrollPx by remember(heroHeightPx) {
            derivedStateOf {
                if (listState.firstVisibleItemIndex == 0) {
                    listState.firstVisibleItemScrollOffset.toFloat()
                } else {
                    heroHeightPx
                }
            }
        }

        // 0f at top of hero poster -> 1f when scrolled past the hero into settings
        val heroScrollFraction by remember(heroHeightPx) {
            derivedStateOf { (scrollPx / heroHeightPx).coerceIn(0f, 1f) }
        }

        // Smooth top header backdrop scrim prevents scrolled cards from bleeding into the status bar
        val headerScrimAlpha by remember {
            derivedStateOf {
                val t = ((heroScrollFraction - 0.48f) / 0.34f).coerceIn(0f, 1f)
                t * t * (3f - 2f * t)
            }
        }

        // Compact AGSL metaball droplet emerges only after the hero camera circle & title clear
        val meltProgress by remember(heroHeightPx) {
            derivedStateOf {
                MetaballMeltMath.collapseProgress(
                    scrollPx = scrollPx - heroHeightPx * 0.54f,
                    maxCollapsePx = heroHeightPx * 0.34f
                )
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 48.dp)
        ) {
            // 1. FULL-BLEED EDITORIAL HERO POSTER (First Screen)
            item(key = "profile_hero_poster") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(heroHeightDp)
                ) {
                    // Full-bleed private photo OR atmospheric Liquid Glass gradient canvas
                    if (avatarBitmap != null) {
                        Image(
                            bitmap = avatarBitmap!!.asImageBitmap(),
                            contentDescription = "Profile photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    val parallax = (scrollPx * 0.22f).coerceIn(0f, heroHeightPx * 0.28f)
                                    translationY = parallax
                                    val zoom = 1f + heroScrollFraction * 0.07f
                                    scaleX = zoom
                                    scaleY = zoom
                                }
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = listOf(
                                            accentColor.copy(alpha = 0.62f),
                                            Color(0xFF0E1B24),
                                            Color(0xFF090E14)
                                        )
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            // Fades out cleanly in the first 35% of scroll so it NEVER collides with the top bar
                            Column(
                                modifier = Modifier
                                    .padding(bottom = 190.dp)
                                    .graphicsLayer {
                                        alpha = (1f - heroScrollFraction * 3.0f).coerceIn(0f, 1f)
                                        translationY = -scrollPx * 0.14f
                                        val s = (1f - heroScrollFraction * 0.25f).coerceIn(0.75f, 1f)
                                        scaleX = s
                                        scaleY = s
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(104.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .border(1.5.dp, Color.White.copy(alpha = 0.36f), CircleShape)
                                        .tactilePress(pressedScale = 0.94f, onClick = ::launchPrivatePhotoPicker),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CameraAlt,
                                        contentDescription = "Set profile photo",
                                        tint = Color.White,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Tap to set a private photo",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = Color.White.copy(alpha = 0.78f)
                                )
                            }
                        }
                    }

                    // Smooth edge-to-edge top & bottom atmospheric vignette (zero harsh edges)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.36f),
                                    0.22f to Color.Transparent,
                                    0.46f to Color.Black.copy(alpha = 0.24f),
                                    0.72f to Color.Black.copy(alpha = 0.72f),
                                    0.92f to Color(0xEB0A0F14),
                                    1.0f to LiquidColors.Background
                                )
                            )
                    )

                    // Foreground Editorial Content anchored cleanly in the lower half of the poster
                    // Gently fades as it exits under the top bar for a seamless transition
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .graphicsLayer {
                                alpha = (1f - ((heroScrollFraction - 0.56f) / 0.32f).coerceIn(0f, 1f))
                            }
                            .padding(horizontal = 20.dp)
                            .padding(bottom = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = draftName.trim().ifBlank { "Music Listener" },
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 34.sp,
                                lineHeight = 38.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.7).sp
                            ),
                            color = Color.White,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "${draftRegion.label} · ${customization.experienceMode.label}",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = Color.White.copy(alpha = 0.86f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "$trackCount songs · $albumCount albums · $favoriteCount liked",
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = Color.White.copy(alpha = 0.72f),
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "100% Private · Stored on this device",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.62f),
                            textAlign = TextAlign.Center,
                            maxLines = 1
                        )

                        Spacer(Modifier.height(20.dp))

                        // 3-Segment Frosted Glass Pill Bar (Pure | Audiophile | Studio)
                        HeroExperienceModeBar(
                            selectedMode = customization.experienceMode,
                            accentColor = accentColor,
                            onSelectMode = onSelectExperienceMode
                        )

                        Spacer(Modifier.height(14.dp))

                        // Frosted Glass Listener Bio Card
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(26.dp))
                                .background(Color.White.copy(alpha = 0.12f))
                                .border(
                                    width = 1.dp,
                                    brush = Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.30f),
                                            Color.White.copy(alpha = 0.08f)
                                        )
                                    ),
                                    shape = RoundedCornerShape(26.dp)
                                )
                                .padding(horizontal = 20.dp, vertical = 18.dp)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(38.dp)
                                        .clip(CircleShape)
                                        .background(accentColor.copy(alpha = 0.32f))
                                        .border(1.dp, Color.White.copy(alpha = 0.45f), CircleShape)
                                        .clickable(onClick = ::launchPrivatePhotoPicker),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (avatarBitmap != null) {
                                        Image(
                                            bitmap = avatarBitmap!!.asImageBitmap(),
                                            contentDescription = null,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        val initial = draftName.trim().firstOrNull()?.uppercaseChar()?.toString()
                                        if (!initial.isNullOrBlank()) {
                                            Text(
                                                text = initial,
                                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                                color = Color.White
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.Person,
                                                contentDescription = null,
                                                tint = Color.White,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = "${listeningFocus.shortLabel} Listener · ${if (customization.isLightMode) "Light" else "Dark"} Glass",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = Color.White.copy(alpha = 0.88f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = draftBio.trim().ifBlank {
                                        "Offline-first sound sanctuary. Your photo, taste profile, and library stay strictly on this device."
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(lineHeight = 18.sp),
                                    color = Color.White.copy(alpha = 0.78f),
                                    textAlign = TextAlign.Center,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        Spacer(Modifier.height(16.dp))

                        // Tappable "Scroll down to customize ⌄" frosted pill cue
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.14f))
                                .border(0.75.dp, Color.White.copy(alpha = 0.24f), CircleShape)
                                .tactilePress(pressedScale = 0.95f) {
                                    scope.launch {
                                        listState.animateScrollToItem(
                                            index = 1,
                                            scrollOffset = -topChromeClearancePx
                                        )
                                    }
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "Scroll down to customize",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                color = Color.White.copy(alpha = 0.90f),
                                maxLines = 1
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.90f),
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // 2. THEME SWITCHER (Our custom LiquidEclipseThemeToggle)
            item(key = "profile_theme_eclipse") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    LiquidGlassContainer(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(24.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Theme Mode",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.2.sp
                                    ),
                                    color = readableAccent
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = if (customization.isLightMode) "Daylight Frosted" else "Deep Liquid Dark",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = LiquidColors.TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Switch light & dark glass",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = LiquidColors.TextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            LiquidEclipseThemeToggle(
                                isDarkMode = !customization.isLightMode,
                                onToggle = { dark -> onToggleLightMode(!dark) }
                            )
                        }
                    }
                }
            }

            // 3. IDENTITY, BIO & PRIVATE PHOTO
            item(key = "profile_identity_bio") {
                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 16.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Profile Identity & Photo",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp
                            ),
                            color = readableAccent
                        )
                        val textFieldColors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = LiquidColors.TextPrimary,
                            unfocusedTextColor = LiquidColors.TextPrimary,
                            focusedBorderColor = accentColor,
                            unfocusedBorderColor = LiquidColors.GlassBorder,
                            focusedLabelColor = readableAccent,
                            unfocusedLabelColor = LiquidColors.TextSecondary,
                            cursorColor = accentColor
                        )
                        OutlinedTextField(
                            value = draftName,
                            onValueChange = {
                                draftName = it
                                onSaveProfile(it.trim(), draftRegion)
                            },
                            singleLine = true,
                            label = { Text("Display name") },
                            placeholder = { Text("e.g. Pratyush", color = LiquidColors.TextMuted) },
                            colors = textFieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = draftBio,
                            onValueChange = {
                                val clipped = it.take(160)
                                draftBio = clipped
                                onSaveBio(clipped)
                            },
                            minLines = 2,
                            maxLines = 3,
                            label = { Text("Listener bio") },
                            placeholder = { Text("Write a short note for your profile card…", color = LiquidColors.TextMuted) },
                            colors = textFieldColors,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(CircleShape)
                                    .background(accentColor.copy(alpha = 0.18f))
                                    .border(1.dp, accentColor.copy(alpha = 0.50f), CircleShape)
                                    .tactilePress(pressedScale = 0.96f, onClick = ::launchPrivatePhotoPicker)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    tint = readableAccent,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (avatarBitmap != null) "Change Photo" else "Set Photo",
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
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Remove photo",
                                        tint = LiquidColors.TextSecondary,
                                        modifier = Modifier.size(16.dp)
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                tint = LiquidColors.TextSecondary.copy(alpha = 0.78f),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "100% private · Saved only in app-private storage · EXIF stripped",
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                color = LiquidColors.TextSecondary.copy(alpha = 0.78f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 4. REGION & LISTENING FOCUS
            item(key = "profile_region_focus") {
                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 16.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Region & Listening Focus",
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
                            UserRegion.entries.forEach { regionOpt ->
                                val selected = draftRegion == regionOpt
                                val crispSubtitle = when (regionOpt) {
                                    UserRegion.GLOBAL -> "Worldwide charts"
                                    UserRegion.INDIA_KERALA -> "Indian & global"
                                }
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
                                        text = crispSubtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = LiquidColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                                        .padding(vertical = 10.dp),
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
                    }
                }
            }

            // 5. ACCENT COLOR SWATCHES
            item(key = "profile_accent") {
                LiquidGlassContainer(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .padding(top = 16.dp),
                    shape = RoundedCornerShape(24.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Accent Color",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.2.sp
                            ),
                            color = readableAccent
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(AccentPreset.entries) { preset ->
                                val sel = customization.accentPreset == preset
                                val swatch = preset.color ?: accentColor
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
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

        // Smooth Top Header Backdrop Scrim (fades in when scrolling into settings so cards
        // NEVER bleed behind the status bar or top buttons)
        if (headerScrimAlpha > 0.005f) {
            val bg = LiquidColors.Background
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(topChromeClearanceDp + 16.dp)
                    .graphicsLayer { alpha = headerScrimAlpha }
                    .background(
                        Brush.verticalGradient(
                            0.0f to bg.copy(alpha = 0.98f),
                            0.68f to bg.copy(alpha = 0.92f),
                            0.86f to bg.copy(alpha = 0.62f),
                            1.0f to Color.Transparent
                        )
                    )
            )
        }

        // Clean Telegram-style centered title that fades in gently on scroll (no Dynamic Island melt pill)
        if (headerScrimAlpha > 0.05f) {
            Text(
                text = draftName.trim().ifBlank { "Profile" },
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (isLight) LiquidColors.TextPrimary else Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = topInset + 16.dp, start = 72.dp, end = 72.dp)
                    .graphicsLayer { alpha = headerScrimAlpha }
            )
        }

        // Top Floating Frosted Chrome: Left `×` Close + Right `•••` Photo Menu
        val chromeBg = if (isLight) {
            lerp(Color.Black.copy(alpha = 0.34f), LiquidColors.SurfaceElevated.copy(alpha = 0.92f), headerScrimAlpha)
        } else {
            Color.Black.copy(alpha = 0.34f + 0.14f * headerScrimAlpha)
        }
        val chromeBorder = if (isLight) {
            lerp(Color.White.copy(alpha = 0.26f), LiquidColors.GlassBorder, headerScrimAlpha)
        } else {
            Color.White.copy(alpha = 0.26f)
        }
        val chromeIconTint = if (isLight) {
            lerp(Color.White, LiquidColors.TextPrimary, headerScrimAlpha)
        } else {
            Color.White
        }

        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(top = topInset + 8.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(chromeBg)
                    .border(0.85.dp, chromeBorder, CircleShape)
                    .tactilePress(pressedScale = 0.92f, onClick = onBack),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close profile",
                    tint = chromeIconTint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Box {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(chromeBg)
                        .border(0.85.dp, chromeBorder, CircleShape)
                        .tactilePress(pressedScale = 0.92f) { showPhotoMenu = true },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreHoriz,
                        contentDescription = "Profile photo options",
                        tint = chromeIconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }

                DropdownMenu(
                    expanded = showPhotoMenu,
                    onDismissRequest = { showPhotoMenu = false },
                    containerColor = LiquidColors.DialogSurface
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = if (avatarBitmap != null) "Change Private Photo" else "Set Private Photo",
                                color = LiquidColors.TextPrimary
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.PhotoLibrary, null, tint = readableAccent)
                        },
                        onClick = {
                            showPhotoMenu = false
                            launchPrivatePhotoPicker()
                        }
                    )
                    if (avatarBitmap != null) {
                        DropdownMenuItem(
                            text = { Text("Remove Photo", color = LiquidColors.TextPrimary) },
                            leadingIcon = {
                                Icon(Icons.Rounded.DeleteOutline, null, tint = LiquidColors.TextSecondary)
                            },
                            onClick = {
                                showPhotoMenu = false
                                scope.launch {
                                    ProfileAvatarStore.clearAvatar(context)
                                    avatarBitmap = null
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

/**
 * 3-segment frosted glass Experience Mode selector bar styled after the reference hero pill
 * (crisp high-contrast active segment + translucent smoked glass inactive segments).
 */
@Composable
private fun HeroExperienceModeBar(
    selectedMode: ExperienceMode,
    accentColor: Color,
    onSelectMode: (ExperienceMode) -> Unit
) {
    val items: List<Triple<ExperienceMode, String, ImageVector>> = listOf(
        Triple(ExperienceMode.PURE_PLAYER, "Pure", Icons.Rounded.Headphones),
        Triple(ExperienceMode.AUDIOPHILE, "Audiophile", Icons.Rounded.Equalizer),
        Triple(ExperienceMode.FULL_STUDIO, "Studio", Icons.Rounded.GraphicEq)
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.14f))
            .border(0.9.dp, Color.White.copy(alpha = 0.24f), CircleShape)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items.forEachIndexed { idx, (mode, label, icon) ->
            val selected = selectedMode == mode
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(if (selected) Color.White else Color.Transparent)
                    .clickable { onSelectMode(mode) }
                    .padding(horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = if (selected) accentColor else Color.White.copy(alpha = 0.80f),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 11.5.sp
                    ),
                    color = if (selected) Color(0xFF0A0F14) else Color.White.copy(alpha = 0.90f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (idx < items.lastIndex && !selected && selectedMode != items[idx + 1].first) {
                Box(
                    modifier = Modifier
                        .width(0.75.dp)
                        .height(22.dp)
                        .background(Color.White.copy(alpha = 0.22f))
                )
            }
        }
    }
}
