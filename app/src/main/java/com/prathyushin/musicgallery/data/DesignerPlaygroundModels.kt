package com.prathyushin.musicgallery.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.prathyushin.musicgallery.ui.components.AppDestination
import com.prathyushin.musicgallery.ui.typography.MusicGalleryFontFamilies
import com.prathyushin.musicgallery.ui.typography.TypographyConfig
import com.prathyushin.musicgallery.ui.typography.TypographyFamilyChoice
import org.json.JSONArray
import org.json.JSONObject

// ── 1. Modular "Build-Your-Own" Now Playing Studio ───────────────────────────

enum class NowPlayingBlock(val label: String) {
    ARTWORK("Artwork / Tactile Deck"),
    TRACK_INFO("Track Title & Artist"),
    SCRUBBER("Scrubber & Time"),
    TRANSPORT("Play / Skip Controls"),
    QUICK_ACTIONS("Action Bar (Queue, Lyrics, FX)")
}

enum class HandDominance(val label: String) {
    CENTER("Balanced Center"),
    LEFT_HANDED("Left-Handed Thumb Zone"),
    RIGHT_HANDED("Right-Handed Thumb Zone")
}

enum class GestureAction(val label: String) {
    TOGGLE_LIKE("Toggle Favorite"),
    PLAY_PAUSE("Play / Pause"),
    OPEN_LYRICS("Open Kinetic Lyrics"),
    OPEN_QUEUE("Open Up Next Queue"),
    OPEN_AUDIO_INFO("Inspect Audio Specs"),
    SLEEP_TIMER("Quick Sleep Timer"),
    AUTOMIX("Start AutoMix Radio"),
    ZEN_MODE("Toggle Zen / Gallery Mode"),
    NONE("Disabled")
}

data class GestureMapping(
    val doubleTapArtwork: GestureAction = GestureAction.TOGGLE_LIKE,
    val swipeUp: GestureAction = GestureAction.OPEN_LYRICS,
    val longPressPlay: GestureAction = GestureAction.SLEEP_TIMER
)

data class ModularNowPlayingConfig(
    val blockOrder: List<NowPlayingBlock> = NowPlayingBlock.entries.toList(),
    val hiddenBlocks: Set<NowPlayingBlock> = emptySet(),
    val handDominance: HandDominance = HandDominance.CENTER,
    val zenGalleryMode: Boolean = false,
    val gestures: GestureMapping = GestureMapping()
) {
    fun moveBlock(index: Int, delta: Int): ModularNowPlayingConfig {
        val target = index + delta
        if (index !in blockOrder.indices || target !in blockOrder.indices) return this
        val mutable = blockOrder.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        return copy(blockOrder = mutable)
    }

    fun toggleVisibility(block: NowPlayingBlock): ModularNowPlayingConfig {
        if (block == NowPlayingBlock.ARTWORK) return this // Always keep primary artwork visible
        val next = if (block in hiddenBlocks) hiddenBlocks - block else hiddenBlocks + block
        return copy(hiddenBlocks = next)
    }
}

// ── 2. Tactile Hardware & Retro-Futuristic Player Skins ──────────────────────

enum class TactileDeckSkin(val label: String, val subtitle: String) {
    LIQUID_GLASS("Liquid Glass Artwork", "Refractive album cover"),
    TRANSPARENT_CASSETTE("Transparent Cassette", "Dual tape reels with real transfer physics"),
    IRIDESCENT_CD_MINIDISC("Iridescent CD / MiniDisc", "Gyroscope rainbow diffraction jewel case"),
    CLICK_WHEEL_DAP("Tactile Click-Wheel", "Frosted rotary DAP wheel with haptic ticks"),
    ANALOG_VU_CRT("Analog VU & CRT Scope", "Backlit twin-needle VU + phosphor oscilloscope")
}

// ── 3. Typography, Kinetic Lyrics & Editorial Craft ──────────────────────────

enum class TypographyTheme(val label: String, val subtitle: String) {
    SWISS_GEOMETRIC_SANS("Swiss Geometric Sans", "Roboto Flex architectural clarity"),
    EDITORIAL_SERIF("Editorial Serif", "Instrument Serif high-contrast display"),
    TECHNICAL_MONOSPACE("Technical Monospace", "Precision audiophile studio instrumentation"),
    ROUNDED_EXPRESSIVE("Expressive Geometric", "Plus Jakarta Sans warm tactile letterforms");

    fun fontFamily(): FontFamily = when (this) {
        SWISS_GEOMETRIC_SANS -> MusicGalleryFontFamilies.interfaceFamily(
            TypographyConfig(primaryFamily = TypographyFamilyChoice.ROBOTO_FLEX)
        )
        EDITORIAL_SERIF -> MusicGalleryFontFamilies.editorialSerif()
        TECHNICAL_MONOSPACE -> FontFamily.Monospace
        ROUNDED_EXPRESSIVE -> MusicGalleryFontFamilies.displayFamily(
            TypographyConfig(primaryFamily = TypographyFamilyChoice.PLUS_JAKARTA_SANS)
        )
    }
}

enum class LyricStageMode(val label: String) {
    CENTERED_KARAOKE("Centered Karaoke"),
    LEFT_EDITORIAL("Left-Aligned Editorial"),
    FLOATING_GLASS_TICKER("Floating Glass Ticker")
}

data class TypographyAndLyricConfig(
    val theme: TypographyTheme = TypographyTheme.SWISS_GEOMETRIC_SANS,
    val weightScale: Float = 1.0f,          // 0.7f (light) .. 1.4f (heavy)
    val letterSpacingSp: Float = 0.0f,      // -0.5f .. 2.0f
    val kineticLyricsEnabled: Boolean = true,
    val lyricStageMode: LyricStageMode = LyricStageMode.CENTERED_KARAOKE,
    val inactiveLineBlurDp: Float = 2.5f,   // 0f .. 8f
    val lineSpacingMultiplier: Float = 1.25f
) {
    fun toTypographyConfig(base: TypographyConfig = TypographyConfig()): TypographyConfig {
        val scaledWeight = (620f * weightScale).toInt().coerceIn(350, 800)
        return when (theme) {
            TypographyTheme.SWISS_GEOMETRIC_SANS -> base.copy(
                primaryFamily = TypographyFamilyChoice.ROBOTO_FLEX,
                editorialSerifEnabled = false,
                displayWeight = scaledWeight,
                tabularNumerals = true
            )
            TypographyTheme.EDITORIAL_SERIF -> base.copy(
                primaryFamily = TypographyFamilyChoice.MANROPE,
                editorialSerifEnabled = true,
                displayWeight = scaledWeight,
                tabularNumerals = true
            )
            TypographyTheme.TECHNICAL_MONOSPACE -> base.copy(
                primaryFamily = TypographyFamilyChoice.ROBOTO_FLEX,
                editorialSerifEnabled = false,
                displayWeight = scaledWeight,
                displayWidth = 96f,
                tabularNumerals = true
            )
            TypographyTheme.ROUNDED_EXPRESSIVE -> base.copy(
                primaryFamily = TypographyFamilyChoice.PLUS_JAKARTA_SANS,
                editorialSerifEnabled = false,
                displayWeight = scaledWeight,
                tabularNumerals = true
            )
        }
    }
}

// ── 4. Adaptive & Context-Aware Layouts & Multi-Tier Surfaces ────────────────

enum class SurfaceThemeMode(
    val label: String,
    val baseColorHex: Long,
    val elevatedColorHex: Long,
    val textPrimaryHex: Long
) {
    PITCH_BLACK_OLED("True Pitch Black OLED", 0xFF000000, 0xFF0B0B0D, 0xFFF7F7FA),
    TONAL_CHARCOAL("4-Level Tonal Charcoal", 0xFF121216, 0xFF1E1E26, 0xFFF7F7FA),
    TINTED_ART_DARK("Tinted Album-Art Dark", 0xFF0F131C, 0xFF1A2232, 0xFFF7F7FA),
    DAYLIGHT_FROSTED("Daylight Frosted Glass", 0xFFEFF3F8, 0xFFFFFFFF, 0xFF11131A),
    AUTO_SUNRISE_SUNSET("Auto Sunrise / Sunset", 0xFF09090B, 0xFF15151C, 0xFFF7F7FA);

    fun resolveBaseColor(hourOfDay: Int): Color {
        if (this == AUTO_SUNRISE_SUNSET) {
            return if (hourOfDay in 7..17) Color(DAYLIGHT_FROSTED.baseColorHex) else Color(PITCH_BLACK_OLED.baseColorHex)
        }
        return Color(baseColorHex)
    }

    fun resolvesToLightMode(hourOfDay: Int = 12): Boolean = when (this) {
        DAYLIGHT_FROSTED -> true
        AUTO_SUNRISE_SUNSET -> hourOfDay in 7..17
        else -> false
    }
}

enum class HomeShelfId(val label: String) {
    CONTINUE_LISTENING("Continue Listening"),
    DAYLIST("Adaptive Daylist"),
    PODCAST_STUDIO("Podcast & Knowledge Studio"),
    MORNING_MIXES("Morning Energy Mixes"),
    WORKOUT_MIXES("Workout & Drive Mixes"),
    LATE_NIGHT_AMBIENT("Late-Night Ambient & Chill"),
    SMART_MIXES("Smart Curated Mixes"),
    ALBUMS("Albums Rail"),
    RECENTLY_ADDED("Recently Added")
}

object HomeOrderEngine {
    val DEFAULT_ORDER = listOf(
        HomeShelfId.CONTINUE_LISTENING,
        HomeShelfId.DAYLIST,
        HomeShelfId.SMART_MIXES,
        HomeShelfId.ALBUMS,
        HomeShelfId.RECENTLY_ADDED,
        HomeShelfId.PODCAST_STUDIO
    )

    /**
     * Self-reordering Home shelves based on time-of-day listening routine.
     * Returns [DEFAULT_ORDER] when [locked] is true.
     */
    fun resolveShelfOrder(hourOfDay: Int, locked: Boolean): List<HomeShelfId> {
        if (locked) return DEFAULT_ORDER
        return when (hourOfDay) {
            in 5..10 -> listOf(
                HomeShelfId.PODCAST_STUDIO,
                HomeShelfId.MORNING_MIXES,
                HomeShelfId.DAYLIST,
                HomeShelfId.CONTINUE_LISTENING,
                HomeShelfId.SMART_MIXES,
                HomeShelfId.ALBUMS
            )
            in 16..20 -> listOf(
                HomeShelfId.WORKOUT_MIXES,
                HomeShelfId.DAYLIST,
                HomeShelfId.CONTINUE_LISTENING,
                HomeShelfId.SMART_MIXES,
                HomeShelfId.RECENTLY_ADDED,
                HomeShelfId.ALBUMS
            )
            in 21..23, in 0..4 -> listOf(
                HomeShelfId.LATE_NIGHT_AMBIENT,
                HomeShelfId.CONTINUE_LISTENING,
                HomeShelfId.DAYLIST,
                HomeShelfId.SMART_MIXES,
                HomeShelfId.ALBUMS,
                HomeShelfId.PODCAST_STUDIO
            )
            else -> DEFAULT_ORDER
        }
    }
}

enum class LiquidNavStyle(val label: String, val shortLabel: String) {
    GLASS_LENS("Glass Lens", "Lens"),
    HOP("Hop", "Hop"),
    LIQUID_NOTCH("Liquid Notch", "Notch"),
    NAME_PILL("Name Pill", "Pill")
}

data class BottomNavConfig(
    val destinations: List<AppDestination> = listOf(
        AppDestination.HOME,
        AppDestination.LIBRARY,
        AppDestination.SEARCH,
        AppDestination.STATS
    ),
    val iconOnly: Boolean = false,
    val isCustomized: Boolean = false,
    val navStyle: LiquidNavStyle = LiquidNavStyle.GLASS_LENS
) {
    fun toggleDestination(dest: AppDestination): BottomNavConfig {
        val current = destinations
        return if (dest in current) {
            if (current.size <= 3) this else copy(destinations = current - dest, isCustomized = true)
        } else {
            if (current.size >= 5) this else copy(destinations = current + dest, isCustomized = true)
        }
    }
}

// ── 5. Glass Lab, Scrubber Studio, Dynamic Icons & UI Profiles ───────────────

data class GlassLabConfig(
    val refractionStrength: Float = 0.65f,  // 0.0 .. 1.0
    val backdropBlurDp: Float = 22f,        // 4 .. 40
    val specularSheen: Float = 0.55f,       // 0.0 .. 1.0
    val borderLuminance: Float = 0.45f,     // 0.0 .. 1.0
    val motionSpeed: Float = 1.0f           // 0.5x (dreamy) .. 1.5x (snappy)
)

enum class ExtendedScrubberStyle(val label: String) {
    MATERIAL_3("Material 3"),
    WAVEFORM("Acoustic Waveform"),
    SMOOTH_BAR("Smooth Liquid Bar"),
    WAVY("Expressive Wave"),
    DOTTED_MATRIX("Dotted Matrix"),
    PARTICLE_TRAIL("Particle Spark Trail"),
    SEGMENTED_CHAPTERS("Segmented Chapter Bars");

    fun toCoreScrubberStyle(): ScrubberStyle = when (this) {
        MATERIAL_3 -> ScrubberStyle.MATERIAL_3
        WAVEFORM, DOTTED_MATRIX, PARTICLE_TRAIL -> ScrubberStyle.WAVEFORM
        WAVY -> ScrubberStyle.WAVY
        SMOOTH_BAR, SEGMENTED_CHAPTERS -> ScrubberStyle.SMOOTH_BAR
    }
}

enum class DynamicLauncherIcon(val label: String, val aliasClassName: String, val swatchHex: Long) {
    LIQUID_GLASS("Liquid Glass", "com.prathyushin.musicgallery.MainActivity", 0xFFD7FF35),
    MATTE_OLED("Matte OLED", "com.prathyushin.musicgallery.IconMatteOledAlias", 0xFF141418),
    AMBER_VINYL("Amber Vinyl", "com.prathyushin.musicgallery.IconAmberVinylAlias", 0xFFFF9F1C),
    NEON_CASSETTE("Neon Cassette", "com.prathyushin.musicgallery.IconNeonCassetteAlias", 0xFFFF4D8D),
    MINIMAL_MONOCHROME("Minimal Mono", "com.prathyushin.musicgallery.IconMinimalMonoAlias", 0xFFE5E7EB),
    MONSOON_PRISM("Monsoon Prism", "com.prathyushin.musicgallery.IconMonsoonPrismAlias", 0xFF38BDF8),
    DIWALI_GOLD("Diwali Gold", "com.prathyushin.musicgallery.IconDiwaliGoldAlias", 0xFFFBBF24),
    SYNTHWAVE_CD("Synthwave CD", "com.prathyushin.musicgallery.IconSynthwaveCdAlias", 0xFFA855F7)
}

object LauncherIconSwitcher {
    fun applyIcon(context: Context, selected: DynamicLauncherIcon): Boolean {
        return runCatching {
            val pm = context.packageManager
            val pkg = context.packageName
            DynamicLauncherIcon.entries.forEach { icon ->
                val state = if (icon == selected) {
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                } else {
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                }
                pm.setComponentEnabledSetting(
                    ComponentName(pkg, icon.aliasClassName),
                    state,
                    PackageManager.DONT_KILL_APP
                )
            }
            true
        }.getOrDefault(false)
    }
}

data class UiProfilePreset(
    val id: String,
    val name: String,
    val deckSkin: TactileDeckSkin,
    val surfaceMode: SurfaceThemeMode,
    val typography: TypographyAndLyricConfig,
    val glassLab: GlassLabConfig,
    val scrubber: ExtendedScrubberStyle,
    val nowPlaying: ModularNowPlayingConfig = ModularNowPlayingConfig(),
    val bindStartHour: Int? = null,
    val bindEndHour: Int? = null,
    val bindBluetoothName: String? = null
) {
    /**
     * Applies this Design Lab profile directly onto the app's live [AppCustomization]
     * so typography, surface mode, glass intensity, and scrubber style stay unified.
     */
    fun applyToCustomization(current: AppCustomization, hourOfDay: Int = 12): AppCustomization {
        val nextGlassIntensity = ((glassLab.refractionStrength + glassLab.specularSheen) * 0.5f)
            .coerceIn(0.25f, 1.0f)
        return current.copy(
            isLightMode = surfaceMode.resolvesToLightMode(hourOfDay),
            glassIntensity = nextGlassIntensity,
            scrubberStyle = scrubber.toCoreScrubberStyle(),
            typographyConfig = typography.toTypographyConfig(current.typographyConfig)
        )
    }
}

object DesignerPlaygroundEngine {
    val BUILT_IN_PROFILES = listOf(
        UiProfilePreset(
            id = "night_drive_oled",
            name = "Night Drive OLED",
            deckSkin = TactileDeckSkin.ANALOG_VU_CRT,
            surfaceMode = SurfaceThemeMode.PITCH_BLACK_OLED,
            typography = TypographyAndLyricConfig(
                theme = TypographyTheme.TECHNICAL_MONOSPACE,
                weightScale = 1.05f,
                letterSpacingSp = 0.6f,
                kineticLyricsEnabled = true,
                lyricStageMode = LyricStageMode.FLOATING_GLASS_TICKER
            ),
            glassLab = GlassLabConfig(
                refractionStrength = 0.45f,
                backdropBlurDp = 16f,
                specularSheen = 0.35f,
                borderLuminance = 0.30f,
                motionSpeed = 1.25f
            ),
            scrubber = ExtendedScrubberStyle.PARTICLE_TRAIL,
            bindStartHour = 21,
            bindEndHour = 4,
            bindBluetoothName = "Car Audio"
        ),
        UiProfilePreset(
            id = "monsoon_editorial",
            name = "Monsoon Editorial",
            deckSkin = TactileDeckSkin.LIQUID_GLASS,
            surfaceMode = SurfaceThemeMode.TINTED_ART_DARK,
            typography = TypographyAndLyricConfig(
                theme = TypographyTheme.EDITORIAL_SERIF,
                weightScale = 0.95f,
                letterSpacingSp = 0.2f,
                kineticLyricsEnabled = true,
                lyricStageMode = LyricStageMode.LEFT_EDITORIAL
            ),
            glassLab = GlassLabConfig(
                refractionStrength = 0.90f,
                backdropBlurDp = 30f,
                specularSheen = 0.80f,
                borderLuminance = 0.65f,
                motionSpeed = 0.70f
            ),
            scrubber = ExtendedScrubberStyle.WAVY
        ),
        UiProfilePreset(
            id = "retro_cassette",
            name = "Retro Cassette",
            deckSkin = TactileDeckSkin.TRANSPARENT_CASSETTE,
            surfaceMode = SurfaceThemeMode.TONAL_CHARCOAL,
            typography = TypographyAndLyricConfig(
                theme = TypographyTheme.TECHNICAL_MONOSPACE,
                weightScale = 1.1f,
                letterSpacingSp = 0.8f,
                kineticLyricsEnabled = false,
                lyricStageMode = LyricStageMode.CENTERED_KARAOKE
            ),
            glassLab = GlassLabConfig(
                refractionStrength = 0.50f,
                backdropBlurDp = 14f,
                specularSheen = 0.60f,
                borderLuminance = 0.50f,
                motionSpeed = 1.0f
            ),
            scrubber = ExtendedScrubberStyle.DOTTED_MATRIX
        ),
        UiProfilePreset(
            id = "daylight_dap",
            name = "Daylight Click-Wheel",
            deckSkin = TactileDeckSkin.CLICK_WHEEL_DAP,
            surfaceMode = SurfaceThemeMode.DAYLIGHT_FROSTED,
            typography = TypographyAndLyricConfig(
                theme = TypographyTheme.SWISS_GEOMETRIC_SANS,
                weightScale = 1.0f,
                letterSpacingSp = 0.0f,
                kineticLyricsEnabled = true,
                lyricStageMode = LyricStageMode.CENTERED_KARAOKE
            ),
            glassLab = GlassLabConfig(
                refractionStrength = 0.75f,
                backdropBlurDp = 24f,
                specularSheen = 0.70f,
                borderLuminance = 0.75f,
                motionSpeed = 1.15f
            ),
            scrubber = ExtendedScrubberStyle.SEGMENTED_CHAPTERS,
            bindStartHour = 7,
            bindEndHour = 17
        )
    )

    fun resolveAutoProfile(
        hourOfDay: Int,
        connectedBluetoothDevice: String?,
        profiles: List<UiProfilePreset> = BUILT_IN_PROFILES
    ): UiProfilePreset? {
        if (!connectedBluetoothDevice.isNullOrBlank()) {
            profiles.firstOrNull { preset ->
                val target = preset.bindBluetoothName
                !target.isNullOrBlank() && connectedBluetoothDevice.contains(target, ignoreCase = true)
            }?.let { return it }
        }
        return profiles.firstOrNull { preset ->
            val start = preset.bindStartHour
            val end = preset.bindEndHour
            if (start == null || end == null) {
                false
            } else if (start <= end) {
                hourOfDay in start..end
            } else {
                hourOfDay >= start || hourOfDay <= end
            }
        }
    }

    fun serializeProfileJson(profile: UiProfilePreset): String {
        fun esc(s: String) = s.replace("\\", "\\\\").replace("\"", "\\\"")
        return buildString {
            append("{")
            append("\"id\":\"${esc(profile.id)}\",")
            append("\"name\":\"${esc(profile.name)}\",")
            append("\"deckSkin\":\"${profile.deckSkin.name}\",")
            append("\"surfaceMode\":\"${profile.surfaceMode.name}\",")
            append("\"typographyTheme\":\"${profile.typography.theme.name}\",")
            append("\"refraction\":${profile.glassLab.refractionStrength},")
            append("\"blurDp\":${profile.glassLab.backdropBlurDp},")
            append("\"motionSpeed\":${profile.glassLab.motionSpeed},")
            append("\"scrubber\":\"${profile.scrubber.name}\"")
            append("}")
        }
    }

    fun serializeProfilesJson(profiles: List<UiProfilePreset>): String {
        val arr = JSONArray()
        profiles.forEach { p ->
            val obj = JSONObject()
            obj.put("id", p.id)
            obj.put("name", p.name)
            obj.put("deckSkin", p.deckSkin.name)
            obj.put("surfaceMode", p.surfaceMode.name)
            obj.put("typographyTheme", p.typography.theme.name)
            obj.put("weightScale", p.typography.weightScale.toDouble())
            obj.put("letterSpacingSp", p.typography.letterSpacingSp.toDouble())
            obj.put("kineticLyricsEnabled", p.typography.kineticLyricsEnabled)
            obj.put("lyricStageMode", p.typography.lyricStageMode.name)
            obj.put("refraction", p.glassLab.refractionStrength.toDouble())
            obj.put("blurDp", p.glassLab.backdropBlurDp.toDouble())
            obj.put("specularSheen", p.glassLab.specularSheen.toDouble())
            obj.put("borderLuminance", p.glassLab.borderLuminance.toDouble())
            obj.put("motionSpeed", p.glassLab.motionSpeed.toDouble())
            obj.put("scrubber", p.scrubber.name)
            if (p.bindStartHour != null) obj.put("bindStartHour", p.bindStartHour)
            if (p.bindEndHour != null) obj.put("bindEndHour", p.bindEndHour)
            if (!p.bindBluetoothName.isNullOrBlank()) obj.put("bindBluetoothName", p.bindBluetoothName)
            arr.put(obj)
        }
        return arr.toString()
    }

    fun deserializeProfilesJson(raw: String): List<UiProfilePreset> {
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id").takeIf { it.isNotBlank() } ?: continue
                    val name = obj.optString("name").takeIf { it.isNotBlank() } ?: continue
                    add(
                        UiProfilePreset(
                            id = id,
                            name = name,
                            deckSkin = runCatching {
                                TactileDeckSkin.valueOf(obj.optString("deckSkin"))
                            }.getOrDefault(TactileDeckSkin.LIQUID_GLASS),
                            surfaceMode = runCatching {
                                SurfaceThemeMode.valueOf(obj.optString("surfaceMode"))
                            }.getOrDefault(SurfaceThemeMode.TONAL_CHARCOAL),
                            typography = TypographyAndLyricConfig(
                                theme = runCatching {
                                    TypographyTheme.valueOf(obj.optString("typographyTheme"))
                                }.getOrDefault(TypographyTheme.SWISS_GEOMETRIC_SANS),
                                weightScale = obj.optDouble("weightScale", 1.0).toFloat().coerceIn(0.7f, 1.4f),
                                letterSpacingSp = obj.optDouble("letterSpacingSp", 0.0).toFloat().coerceIn(-0.5f, 2.0f),
                                kineticLyricsEnabled = obj.optBoolean("kineticLyricsEnabled", true),
                                lyricStageMode = runCatching {
                                    LyricStageMode.valueOf(obj.optString("lyricStageMode"))
                                }.getOrDefault(LyricStageMode.CENTERED_KARAOKE)
                            ),
                            glassLab = GlassLabConfig(
                                refractionStrength = obj.optDouble("refraction", 0.65).toFloat().coerceIn(0f, 1f),
                                backdropBlurDp = obj.optDouble("blurDp", 22.0).toFloat().coerceIn(4f, 40f),
                                specularSheen = obj.optDouble("specularSheen", 0.55).toFloat().coerceIn(0f, 1f),
                                borderLuminance = obj.optDouble("borderLuminance", 0.45).toFloat().coerceIn(0f, 1f),
                                motionSpeed = obj.optDouble("motionSpeed", 1.0).toFloat().coerceIn(0.5f, 1.5f)
                            ),
                            scrubber = runCatching {
                                ExtendedScrubberStyle.valueOf(obj.optString("scrubber"))
                            }.getOrDefault(ExtendedScrubberStyle.MATERIAL_3),
                            bindStartHour = if (obj.has("bindStartHour")) obj.optInt("bindStartHour") else null,
                            bindEndHour = if (obj.has("bindEndHour")) obj.optInt("bindEndHour") else null,
                            bindBluetoothName = obj.optString("bindBluetoothName").takeIf { it.isNotBlank() }
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }
}
