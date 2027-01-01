package com.prathyushin.musicgallery.data

import android.content.Context
import com.prathyushin.musicgallery.model.Track
import org.json.JSONArray
import org.json.JSONObject
import com.prathyushin.musicgallery.widget.WidgetCornerProfile
import com.prathyushin.musicgallery.widget.WidgetSurfaceTheme
import com.prathyushin.musicgallery.widget.WidgetVisualConfig
import com.prathyushin.musicgallery.radio.AlgorithmConfig
import com.prathyushin.musicgallery.radio.RadioEngineMode
import com.prathyushin.musicgallery.ui.components.AppDestination
import com.prathyushin.musicgallery.ui.typography.TypographyConfig
import com.prathyushin.musicgallery.ui.typography.TypographyFamilyChoice

data class RestoredMusicSession(
    val queueIds: List<Long>,
    val currentTrackId: Long?,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: Int
)

enum class UserRegion(val label: String, val subtitle: String) {
    GLOBAL("Global", "Standard international seasons"),
    INDIA_KERALA("India", "Indian seasons & festival vibes")
}

class SessionStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isOnboardingCompleted(): Boolean = prefs.getBoolean(KEY_ONBOARDING_DONE, false)

    fun saveUserProfile(name: String, region: UserRegion) {
        prefs.edit()
            .putString(KEY_USER_NAME, name.trim())
            .putString(KEY_USER_REGION, region.name)
            .putBoolean(KEY_ONBOARDING_DONE, true)
            .apply()
    }

    fun getUserName(): String = prefs.getString(KEY_USER_NAME, "").orEmpty()

    fun saveUserBio(bio: String) {
        prefs.edit().putString(KEY_USER_BIO, bio.trim().take(160)).apply()
    }

    fun getUserBio(): String = prefs.getString(KEY_USER_BIO, "").orEmpty()

    fun getUserRegion(): UserRegion {
        val raw = prefs.getString(KEY_USER_REGION, UserRegion.GLOBAL.name)
        return runCatching { UserRegion.valueOf(raw ?: UserRegion.GLOBAL.name) }
            .getOrDefault(UserRegion.GLOBAL)
    }

    fun saveSeasonPreference(prefName: String) {
        // Locked to ON (AUTO) or OFF only; manual season switching is disallowed.
        val normalized = if (prefName.equals("OFF", ignoreCase = true)) "OFF" else "AUTO"
        prefs.edit().putString(KEY_SEASON_PREF, normalized).apply()
    }

    fun getSeasonPreference(): String {
        val raw = prefs.getString(KEY_SEASON_PREF, "AUTO") ?: "AUTO"
        return if (raw.equals("OFF", ignoreCase = true)) "OFF" else "AUTO"
    }

    fun saveCustomization(c: AppCustomization) {
        prefs.edit()
            .putString(KEY_ACCENT_PRESET, c.accentPreset.name)
            .putString(KEY_CORNER_STYLE, c.cornerStyle.name)
            .putString(KEY_COVER_STYLE, c.playerCoverStyle.name)
            .putString(KEY_SCRUBBER_STYLE, c.scrubberStyle.name)
            .putBoolean(KEY_SHOW_QUICK_PICKS, c.showQuickPicks)
            .putBoolean(KEY_SHOW_SMART_MIXES, c.showSmartMixes)
            .putBoolean(KEY_SHOW_ALBUMS, c.showAlbumsRail)
            .putBoolean(KEY_SHOW_RECENT, c.showRecentlyAdded)
            .putBoolean(KEY_SHOW_TRENDING_ONLINE, c.showTrendingOnline)
            .putString(KEY_HOME_SECTION_ORDER, c.normalizedHomeSectionOrder().joinToString(",") { it.name })
            .putBoolean(KEY_LIGHT_MODE, c.isLightMode)
            .putBoolean(KEY_SEASONAL_ENABLED, c.seasonalEffectsEnabled)
            .putString(KEY_EXPERIENCE_MODE, c.experienceMode.name)
            .putString(KEY_UI_DESIGN_STYLE, c.uiDesignStyle.name)
            .putBoolean(KEY_SHOW_NERO_BARCODE_FOOTER, c.showNeroBarcodeFooter)
            .putString(KEY_GLASS_SHADER_PRESET, c.glassShaderPreset.name)
            .putFloat(KEY_GLASS_INTENSITY, c.glassIntensity.coerceIn(0.25f, 1.0f))
            .putString(KEY_TYPO_FAMILY, c.typographyConfig.primaryFamily.name)
            .putBoolean(KEY_TYPO_EDITORIAL_SERIF, c.typographyConfig.editorialSerifEnabled)
            .putInt(KEY_TYPO_DISPLAY_WEIGHT, c.typographyConfig.safeDisplayWeight)
            .putFloat(KEY_TYPO_DISPLAY_WIDTH, c.typographyConfig.safeDisplayWidth)
            .putFloat(KEY_TYPO_DISPLAY_GRADE, c.typographyConfig.safeDisplayGrade)
            .putInt(KEY_TYPO_INTERFACE_WEIGHT_OFFSET, c.typographyConfig.safeInterfaceWeightOffset)
            .putBoolean(KEY_TYPO_TABULAR_NUMERALS, c.typographyConfig.tabularNumerals)
            .putString(
                KEY_BOTTOM_NAV_DESTINATIONS,
                c.bottomNavConfig.destinations.joinToString(",") { it.name }
            )
            .putBoolean(KEY_BOTTOM_NAV_ICON_ONLY, c.bottomNavConfig.iconOnly)
            .putBoolean(KEY_BOTTOM_NAV_CUSTOMIZED, c.bottomNavConfig.isCustomized)
            .putString(KEY_BOTTOM_NAV_STYLE, c.bottomNavConfig.navStyle.name)
            .putBoolean(KEY_ELASTIC_OVERSCROLL, c.elasticOverscrollEnabled)
            .apply()
    }

    fun loadCustomization(): AppCustomization {
        val rawDestinations = prefs.getString(KEY_BOTTOM_NAV_DESTINATIONS, null)
        val parsedDestinations = rawDestinations
            ?.split(",")
            ?.mapNotNull { token -> runCatching { AppDestination.valueOf(token.trim()) }.getOrNull() }
            ?.distinct()
            ?.takeIf { it.size >= 3 }
            ?: BottomNavConfig().destinations

        return AppCustomization(
            accentPreset = runCatching {
                AccentPreset.valueOf(prefs.getString(KEY_ACCENT_PRESET, AccentPreset.DYNAMIC.name)!!)
            }.getOrDefault(AccentPreset.DYNAMIC),
            cornerStyle = runCatching {
                CornerStyle.valueOf(prefs.getString(KEY_CORNER_STYLE, CornerStyle.BALANCED.name)!!)
            }.getOrDefault(CornerStyle.BALANCED),
            playerCoverStyle = runCatching {
                PlayerCoverStyle.valueOf(prefs.getString(KEY_COVER_STYLE, PlayerCoverStyle.COVER_FLOW.name)!!)
            }.getOrDefault(PlayerCoverStyle.COVER_FLOW),
            scrubberStyle = runCatching {
                ScrubberStyle.valueOf(prefs.getString(KEY_SCRUBBER_STYLE, ScrubberStyle.MATERIAL_3.name)!!)
            }.getOrDefault(ScrubberStyle.MATERIAL_3),
            showQuickPicks = prefs.getBoolean(KEY_SHOW_QUICK_PICKS, true),
            showSmartMixes = prefs.getBoolean(KEY_SHOW_SMART_MIXES, true),
            showAlbumsRail = prefs.getBoolean(KEY_SHOW_ALBUMS, true),
            showRecentlyAdded = prefs.getBoolean(KEY_SHOW_RECENT, true),
            showTrendingOnline = prefs.getBoolean(KEY_SHOW_TRENDING_ONLINE, true),
            homeSectionOrder = prefs.getString(KEY_HOME_SECTION_ORDER, null)
                ?.split(",")
                ?.mapNotNull { token -> HomeSection.entries.firstOrNull { it.name == token.trim() } }
                ?.takeIf { it.isNotEmpty() }
                ?: HomeSection.entries,
            isLightMode = prefs.getBoolean(KEY_LIGHT_MODE, false),
            seasonalEffectsEnabled = prefs.getBoolean(KEY_SEASONAL_ENABLED, true),
            experienceMode = runCatching {
                ExperienceMode.valueOf(prefs.getString(KEY_EXPERIENCE_MODE, ExperienceMode.FULL_STUDIO.name)!!)
            }.getOrDefault(ExperienceMode.FULL_STUDIO),
            uiDesignStyle = runCatching {
                UiDesignStyle.valueOf(prefs.getString(KEY_UI_DESIGN_STYLE, UiDesignStyle.LIQUID_GLASS.name)!!)
            }.getOrDefault(UiDesignStyle.LIQUID_GLASS),
            showNeroBarcodeFooter = prefs.getBoolean(KEY_SHOW_NERO_BARCODE_FOOTER, true),
            glassShaderPreset = runCatching {
                GlassShaderPreset.valueOf(prefs.getString(KEY_GLASS_SHADER_PRESET, GlassShaderPreset.AURORA_SILK.name)!!)
            }.getOrDefault(GlassShaderPreset.AURORA_SILK),
            glassIntensity = prefs.getFloat(KEY_GLASS_INTENSITY, 0.72f).coerceIn(0.25f, 1.0f),
            typographyConfig = TypographyConfig(
                primaryFamily = runCatching {
                    TypographyFamilyChoice.valueOf(
                        prefs.getString(KEY_TYPO_FAMILY, TypographyFamilyChoice.ROBOTO_FLEX.name)!!
                    )
                }.getOrDefault(TypographyFamilyChoice.ROBOTO_FLEX),
                editorialSerifEnabled = prefs.getBoolean(KEY_TYPO_EDITORIAL_SERIF, true),
                displayWeight = prefs.getInt(KEY_TYPO_DISPLAY_WEIGHT, 620).coerceIn(350, 800),
                displayWidth = prefs.getFloat(KEY_TYPO_DISPLAY_WIDTH, 104f).coerceIn(75f, 125f),
                displayGrade = prefs.getFloat(KEY_TYPO_DISPLAY_GRADE, 0f).coerceIn(-100f, 100f),
                interfaceWeightOffset = prefs.getInt(KEY_TYPO_INTERFACE_WEIGHT_OFFSET, 0).coerceIn(-100, 120),
                tabularNumerals = prefs.getBoolean(KEY_TYPO_TABULAR_NUMERALS, true)
            ),
            bottomNavConfig = BottomNavConfig(
                destinations = parsedDestinations,
                iconOnly = prefs.getBoolean(KEY_BOTTOM_NAV_ICON_ONLY, false),
                isCustomized = prefs.getBoolean(KEY_BOTTOM_NAV_CUSTOMIZED, false),
                navStyle = runCatching {
                    LiquidNavStyle.valueOf(
                        prefs.getString(KEY_BOTTOM_NAV_STYLE, LiquidNavStyle.GLASS_LENS.name)!!
                    )
                }.getOrDefault(LiquidNavStyle.GLASS_LENS)
            ),
            elasticOverscrollEnabled = true
        )
    }

    fun saveCustomProfiles(profiles: List<UiProfilePreset>) {
        val json = DesignerPlaygroundEngine.serializeProfilesJson(profiles)
        prefs.edit().putString(KEY_CUSTOM_UI_PROFILES, json).apply()
    }

    fun loadCustomProfiles(): List<UiProfilePreset> {
        val raw = prefs.getString(KEY_CUSTOM_UI_PROFILES, "").orEmpty()
        return DesignerPlaygroundEngine.deserializeProfilesJson(raw)
    }

    fun saveActiveProfileId(profileId: String) {
        prefs.edit().putString(KEY_ACTIVE_UI_PROFILE_ID, profileId).apply()
    }

    fun loadActiveProfileId(): String? =
        prefs.getString(KEY_ACTIVE_UI_PROFILE_ID, null)?.takeIf { it.isNotBlank() }

    fun saveLiveWeatherEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LIVE_WEATHER_ENABLED, enabled).apply()
    }

    fun isLiveWeatherEnabled(): Boolean = prefs.getBoolean(KEY_LIVE_WEATHER_ENABLED, true)

    fun saveWeatherCityId(cityId: String) {
        prefs.edit().putString(KEY_WEATHER_CITY_ID, cityId).apply()
    }

    fun getWeatherCityId(): String = prefs.getString(KEY_WEATHER_CITY_ID, "kochi") ?: "kochi"

    fun saveLastWeatherSnapshot(summary: String, tempC: Float, weatherCode: Int) {
        prefs.edit()
            .putString(KEY_LAST_WEATHER_SUMMARY, summary)
            .putFloat(KEY_LAST_WEATHER_TEMP, tempC)
            .putInt(KEY_LAST_WEATHER_CODE, weatherCode)
            .apply()
    }

    fun getLastWeatherSummary(): String = prefs.getString(KEY_LAST_WEATHER_SUMMARY, "").orEmpty()

    fun getLastWeatherTempC(): Float? =
        if (prefs.contains(KEY_LAST_WEATHER_TEMP)) prefs.getFloat(KEY_LAST_WEATHER_TEMP, 0f) else null

    fun getLastWeatherCode(): Int? =
        if (prefs.contains(KEY_LAST_WEATHER_CODE)) prefs.getInt(KEY_LAST_WEATHER_CODE, -1) else null

    fun saveAlgorithmConfig(config: AlgorithmConfig) {
        prefs.edit()
            .putString(KEY_ALGO_MODE, config.radioMode.name)
            .putInt(KEY_ALGO_DIVERSITY, config.artistDiversityWindow.coerceIn(1, 10))
            .putBoolean(KEY_ALGO_AUTO_QUEUE, config.autoQueueSimilar)
            .putBoolean(KEY_ALGO_SKIP_LEARN, config.skipLearningEnabled)
            .putBoolean(KEY_ALGO_SMOOTH_FLOW, config.smoothEnergyTransitions)
            .apply()
    }

    fun loadAlgorithmConfig(): AlgorithmConfig {
        val mode = runCatching {
            RadioEngineMode.valueOf(prefs.getString(KEY_ALGO_MODE, RadioEngineMode.BALANCED.name)!!)
        }.getOrDefault(RadioEngineMode.BALANCED)
        return AlgorithmConfig(
            radioMode = mode,
            artistDiversityWindow = prefs.getInt(KEY_ALGO_DIVERSITY, 5).coerceIn(1, 10),
            autoQueueSimilar = prefs.getBoolean(KEY_ALGO_AUTO_QUEUE, true),
            skipLearningEnabled = prefs.getBoolean(KEY_ALGO_SKIP_LEARN, true),
            smoothEnergyTransitions = prefs.getBoolean(KEY_ALGO_SMOOTH_FLOW, true)
        )
    }

    fun setVolumeNormalizationEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_VOLUME_NORM, enabled).apply()
    }

    fun isVolumeNormalizationEnabled(): Boolean = prefs.getBoolean(KEY_VOLUME_NORM, true)

    fun setHeadsetAutoResumeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_HEADSET_AUTO_RESUME, enabled).apply()
    }

    fun isHeadsetAutoResumeEnabled(): Boolean = prefs.getBoolean(KEY_HEADSET_AUTO_RESUME, false)

    fun isBluetoothAutoResumeEnabled(): Boolean = prefs.getBoolean(KEY_BLUETOOTH_AUTO_RESUME, true)
    fun setBluetoothAutoResumeEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_BLUETOOTH_AUTO_RESUME, enabled).apply()
    }

    fun wasPlayingBeforeBtDisconnect(): Boolean = prefs.getBoolean(KEY_WAS_PLAYING_BEFORE_BT_DISCONNECT, false)
    fun setWasPlayingBeforeBtDisconnect(wasPlaying: Boolean) {
        prefs.edit().putBoolean(KEY_WAS_PLAYING_BEFORE_BT_DISCONNECT, wasPlaying).apply()
    }

    fun isShowAudioInfoEnabled(): Boolean = prefs.getBoolean(KEY_SHOW_AUDIO_INFO, true)
    fun setShowAudioInfoEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_AUDIO_INFO, enabled).apply()
    }

    fun getExcludedFolders(): Set<String> =
        prefs.getStringSet(KEY_EXCLUDED_FOLDERS, emptySet()).orEmpty().toSet()

    fun setExcludedFolders(folders: Set<String>) {
        prefs.edit().putStringSet(KEY_EXCLUDED_FOLDERS, folders.toSet()).apply()
    }

    fun getPinnedMixTitles(): Set<String> =
        prefs.getStringSet(KEY_PINNED_MIXES, emptySet()).orEmpty().toSet()

    fun togglePinnedMixTitle(title: String): Set<String> {
        val current = getPinnedMixTitles().toMutableSet()
        if (!current.add(title)) current.remove(title)
        prefs.edit().putStringSet(KEY_PINNED_MIXES, current).apply()
        return current
    }

    fun setSkipSilenceEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SKIP_SILENCE, enabled).apply()
    }

    fun isSkipSilenceEnabled(): Boolean = prefs.getBoolean(KEY_SKIP_SILENCE, false)

    fun setShakeToSkipEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_SHAKE_SKIP, enabled).apply()
    }

    fun isShakeToSkipEnabled(): Boolean = prefs.getBoolean(KEY_SHAKE_SKIP, false)

    fun setLockScreenPlayerEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_SCREEN_PLAYER, enabled).apply()
    }

    fun isLockScreenPlayerEnabled(): Boolean = prefs.getBoolean(KEY_LOCK_SCREEN_PLAYER, true)

    /** Tier-2 Power-User Auto-Launch Lock Screen (OFF by default, gated on SYSTEM_ALERT_WINDOW). */
    fun setLockScreenAutoLaunchEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK_SCREEN_AUTO_LAUNCH, enabled).apply()
    }

    fun isLockScreenAutoLaunchEnabled(): Boolean = prefs.getBoolean(KEY_LOCK_SCREEN_AUTO_LAUNCH, false)

    fun setLockScreenGlassTint(tint: Float) {
        prefs.edit().putFloat(KEY_LOCK_SCREEN_GLASS_TINT, tint.coerceIn(0.15f, 0.92f)).apply()
    }

    fun getLockScreenGlassTint(): Float = prefs.getFloat(KEY_LOCK_SCREEN_GLASS_TINT, 0.52f).coerceIn(0.15f, 0.92f)

    fun setAodGhostArtEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_AOD_GHOST_ART, enabled).apply()
    }

    fun isAodGhostArtEnabled(): Boolean = prefs.getBoolean(KEY_AOD_GHOST_ART, false)

    fun setAodBatteryFloorPercent(percent: Int) {
        prefs.edit().putInt(KEY_AOD_BATTERY_FLOOR, percent.coerceIn(5, 40)).apply()
    }

    fun getAodBatteryFloorPercent(): Int = prefs.getInt(KEY_AOD_BATTERY_FLOOR, 15).coerceIn(5, 40)

    fun setStandByKeepBrightEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STANDBY_KEEP_BRIGHT, enabled).apply()
    }

    fun isStandByKeepBrightEnabled(): Boolean = prefs.getBoolean(KEY_STANDBY_KEEP_BRIGHT, false)

    fun setStandByRedNightstandEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_STANDBY_RED_NIGHTSTAND, enabled).apply()
    }

    fun isStandByRedNightstandEnabled(): Boolean = prefs.getBoolean(KEY_STANDBY_RED_NIGHTSTAND, true)

    fun saveWidgetConfig(appWidgetId: Int, config: WidgetVisualConfig) {
        prefs.edit()
            .putString("widget_theme_$appWidgetId", config.theme.name)
            .putFloat("widget_opacity_$appWidgetId", config.glassOpacity.coerceIn(0.45f, 1.0f))
            .putString("widget_corner_$appWidgetId", config.cornerProfile.name)
            .putBoolean("widget_badge_$appWidgetId", config.showAudioBadge)
            .putBoolean("widget_wave_$appWidgetId", config.showWaveform)
            .putBoolean("widget_chrono_$appWidgetId", config.showChronometer)
            .apply()
    }

    fun loadWidgetConfig(appWidgetId: Int): WidgetVisualConfig {
        val theme = runCatching {
            WidgetSurfaceTheme.valueOf(
                prefs.getString("widget_theme_$appWidgetId", WidgetSurfaceTheme.LIQUID_GLASS_DYNAMIC.name)!!
            )
        }.getOrDefault(WidgetSurfaceTheme.LIQUID_GLASS_DYNAMIC)
        val corner = runCatching {
            WidgetCornerProfile.valueOf(
                prefs.getString("widget_corner_$appWidgetId", WidgetCornerProfile.BALANCED.name)!!
            )
        }.getOrDefault(WidgetCornerProfile.BALANCED)
        return WidgetVisualConfig(
            theme = theme,
            glassOpacity = prefs.getFloat("widget_opacity_$appWidgetId", 0.78f).coerceIn(0.45f, 1.0f),
            cornerProfile = corner,
            showAudioBadge = prefs.getBoolean("widget_badge_$appWidgetId", true),
            showWaveform = prefs.getBoolean("widget_wave_$appWidgetId", true),
            showChronometer = prefs.getBoolean("widget_chrono_$appWidgetId", true)
        )
    }

    fun setMusicHapticsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_MUSIC_HAPTICS, enabled).apply()
    }

    fun isMusicHapticsEnabled(): Boolean = prefs.getBoolean(KEY_MUSIC_HAPTICS, false)

    fun getExcludedTasteTitles(): Set<String> =
        prefs.getStringSet(KEY_EXCLUDED_TASTE, emptySet()).orEmpty().toSet()

    fun toggleExcludedTasteTitle(title: String): Set<String> {
        val current = getExcludedTasteTitles().toMutableSet()
        if (!current.add(title)) current.remove(title)
        prefs.edit().putStringSet(KEY_EXCLUDED_TASTE, current).apply()
        return current
    }

    fun saveLastCollection(title: String, subtitle: String) {
        if (title.isBlank()) return
        prefs.edit()
            .putString(KEY_LAST_COLLECTION_TITLE, title)
            .putString(KEY_LAST_COLLECTION_SUBTITLE, subtitle)
            .apply()
    }

    fun getLastCollection(): Pair<String, String>? {
        val t = prefs.getString(KEY_LAST_COLLECTION_TITLE, null)?.takeIf { it.isNotBlank() } ?: return null
        val s = prefs.getString(KEY_LAST_COLLECTION_SUBTITLE, "").orEmpty()
        return t to s
    }

    fun saveAppMode(mode: String) {
        prefs.edit().putString(KEY_APP_MODE, mode).apply()
    }

    fun getAppMode(): String = prefs.getString(KEY_APP_MODE, MODE_MUSIC) ?: MODE_MUSIC

    fun saveMusicSession(
        queueIds: List<Long>,
        currentTrackId: Long?,
        positionMs: Long,
        shuffleEnabled: Boolean,
        repeatMode: Int
    ) {
        val serializedIds = queueIds.take(200).joinToString(",")
        prefs.edit()
            .putString(KEY_QUEUE_IDS, serializedIds)
            .putLong(KEY_CURRENT_TRACK_ID, currentTrackId ?: -1L)
            .putLong(KEY_POSITION_MS, positionMs.coerceAtLeast(0L))
            .putBoolean(KEY_SHUFFLE, shuffleEnabled)
            .putInt(KEY_REPEAT, repeatMode)
            .apply()
    }

    fun loadMusicSession(): RestoredMusicSession? {
        val rawIds = prefs.getString(KEY_QUEUE_IDS, "").orEmpty()
        if (rawIds.isBlank()) return null
        val ids = rawIds.split(",").mapNotNull { it.toLongOrNull() }
        if (ids.isEmpty()) return null
        val currentId = prefs.getLong(KEY_CURRENT_TRACK_ID, -1L).takeIf { it > 0L }
        return RestoredMusicSession(
            queueIds = ids,
            currentTrackId = currentId,
            positionMs = prefs.getLong(KEY_POSITION_MS, 0L),
            shuffleEnabled = prefs.getBoolean(KEY_SHUFFLE, false),
            repeatMode = prefs.getInt(KEY_REPEAT, 0)
        )
    }

    fun getSavedPodcastFeeds(): List<String> {
        val raw = prefs.getStringSet(KEY_PODCAST_FEEDS, emptySet()).orEmpty()
        return raw.sorted()
    }

    fun addPodcastFeed(feedUrl: String) {
        val current = prefs.getStringSet(KEY_PODCAST_FEEDS, emptySet()).orEmpty().toMutableSet()
        current.add(feedUrl.trim())
        prefs.edit().putStringSet(KEY_PODCAST_FEEDS, current).apply()
    }

    fun removePodcastFeed(feedUrl: String) {
        val current = prefs.getStringSet(KEY_PODCAST_FEEDS, emptySet()).orEmpty().toMutableSet()
        current.remove(feedUrl)
        prefs.edit().putStringSet(KEY_PODCAST_FEEDS, current).apply()
    }

    fun saveEpisodeProgress(episodeId: String, positionMs: Long) {
        prefs.edit().putLong("ep_pos_$episodeId", positionMs.coerceAtLeast(0L)).apply()
    }

    fun getEpisodeProgress(episodeId: String): Long {
        return prefs.getLong("ep_pos_$episodeId", 0L)
    }

    fun getListeningFocus(): ListeningFocus =
        runCatching {
            ListeningFocus.valueOf(prefs.getString(KEY_LISTENING_FOCUS, ListeningFocus.BOTH.name)!!)
        }.getOrDefault(ListeningFocus.BOTH)

    fun saveListeningFocus(focus: ListeningFocus) {
        prefs.edit().putString(KEY_LISTENING_FOCUS, focus.name).apply()
    }

    fun getWeeklyGoalMinutes(): Int =
        prefs.getInt(KEY_WEEKLY_GOAL_MINUTES, ListeningSessionEngine.DEFAULT_WEEKLY_GOAL_MINUTES)
            .coerceIn(60, 1200)

    fun saveWeeklyGoalMinutes(minutes: Int) {
        prefs.edit().putInt(KEY_WEEKLY_GOAL_MINUTES, minutes.coerceIn(60, 1200)).apply()
    }

    fun getCompletedSessionsCount(): Int =
        prefs.getInt(KEY_COMPLETED_SESSIONS, 0).coerceAtLeast(0)

    fun incrementCompletedSessionsCount(): Int {
        val next = getCompletedSessionsCount() + 1
        prefs.edit().putInt(KEY_COMPLETED_SESSIONS, next).apply()
        return next
    }

    fun getDailyReminderHour(): Int? {
        val h = prefs.getInt(KEY_DAILY_REMINDER_HOUR, -1)
        return if (h in 0..23) h else null
    }

    fun saveDailyReminderHour(hour: Int?) {
        prefs.edit().putInt(KEY_DAILY_REMINDER_HOUR, hour?.coerceIn(0, 23) ?: -1).apply()
    }

    /**
     * Exact, idempotent migration for smart notification opt-in:
     * - If KEY_SMART_REMINDERS_ENABLED was explicitly stored previously (true or false), preserve it
     *   and mark KEY_SMART_REMINDERS_EXPLICIT_CHOICE = true.
     * - If KEY_SMART_REMINDERS_ENABLED is absent (legacy implicit-on or brand-new install), set it to
     *   false and mark KEY_SMART_REMINDERS_EXPLICIT_CHOICE = false.
     * - Writes schema version + explicit-choice marker atomically so reopening never resets user choice.
     */
    fun ensureNotificationPrefsMigrated() {
        val currentVersion = prefs.getInt(KEY_NOTIF_PREFS_SCHEMA_VERSION, 0)
        if (currentVersion >= NOTIF_PREFS_SCHEMA_VERSION) return
        synchronized(SessionStore::class.java) {
            if (prefs.getInt(KEY_NOTIF_PREFS_SCHEMA_VERSION, 0) >= NOTIF_PREFS_SCHEMA_VERSION) return
            val hasStoredChoice = prefs.contains(KEY_SMART_REMINDERS_ENABLED)
            val resolvedEnabled = if (hasStoredChoice) {
                prefs.getBoolean(KEY_SMART_REMINDERS_ENABLED, false)
            } else {
                false
            }
            prefs.edit()
                .putBoolean(KEY_SMART_REMINDERS_ENABLED, resolvedEnabled)
                .putBoolean(KEY_SMART_REMINDERS_EXPLICIT_CHOICE, hasStoredChoice)
                .putInt(KEY_NOTIF_PREFS_SCHEMA_VERSION, NOTIF_PREFS_SCHEMA_VERSION)
                .commit()
        }
    }

    fun isSmartRemindersEnabled(): Boolean {
        ensureNotificationPrefsMigrated()
        return prefs.getBoolean(KEY_SMART_REMINDERS_ENABLED, false)
    }

    fun hasExplicitSmartRemindersChoice(): Boolean {
        ensureNotificationPrefsMigrated()
        return prefs.getBoolean(KEY_SMART_REMINDERS_EXPLICIT_CHOICE, false)
    }

    fun setSmartRemindersEnabled(enabled: Boolean) {
        prefs.edit()
            .putBoolean(KEY_SMART_REMINDERS_ENABLED, enabled)
            .putBoolean(KEY_SMART_REMINDERS_EXPLICIT_CHOICE, true)
            .putInt(KEY_NOTIF_PREFS_SCHEMA_VERSION, NOTIF_PREFS_SCHEMA_VERSION)
            .commit()
    }

    fun getSmartSuggestionsWeeklyBudget(): Int =
        prefs.getInt(KEY_SMART_WEEKLY_BUDGET, NotificationPolicyEngine.DEFAULT_GLOBAL_WEEKLY_BUDGET)
            .coerceIn(1, NotificationPolicyEngine.HARD_MAX_GLOBAL_WEEKLY_BUDGET)

    fun setSmartSuggestionsWeeklyBudget(budget: Int) {
        prefs.edit()
            .putInt(
                KEY_SMART_WEEKLY_BUDGET,
                budget.coerceIn(1, NotificationPolicyEngine.HARD_MAX_GLOBAL_WEEKLY_BUDGET)
            )
            .apply()
    }

    fun getSmartSuggestionsPausedUntilMs(): Long =
        prefs.getLong(KEY_SMART_PAUSED_UNTIL_MS, 0L)

    fun setSmartSuggestionsPausedUntilMs(pausedUntilMs: Long) {
        prefs.edit().putLong(KEY_SMART_PAUSED_UNTIL_MS, pausedUntilMs.coerceAtLeast(0L)).apply()
    }

    fun getLastActivePlayAtMs(): Long =
        prefs.getLong(KEY_LAST_ACTIVE_PLAY_MS, 0L)

    fun saveLastActivePlayAtMs(tsMs: Long) {
        prefs.edit().putLong(KEY_LAST_ACTIVE_PLAY_MS, tsMs).apply()
    }

    fun getLastEngagementNotifAtMs(): Long =
        prefs.getLong(KEY_LAST_ENGAGEMENT_NOTIF_MS, 0L)

    fun saveLastEngagementNotifAtMs(tsMs: Long) {
        prefs.edit().putLong(KEY_LAST_ENGAGEMENT_NOTIF_MS, tsMs).apply()
    }


    fun saveSavedStreamTracks(tracks: Map<Long, Track>) {
        val arr = JSONArray()
        tracks.values.take(250).forEach { t ->
            val uri = t.contentUri?.trim().orEmpty()
            if (uri.startsWith("http://", ignoreCase = true) ||
                uri.startsWith("https://", ignoreCase = true) ||
                uri.startsWith("mg://", ignoreCase = true)
            ) {
                arr.put(
                    JSONObject().apply {
                        put("id", t.id)
                        put("title", t.title)
                        put("artist", t.artist)
                        put("album", t.album)
                        put("durationMs", t.durationMs)
                        put("artworkUri", t.artworkUri ?: "")
                        put("contentUri", uri)
                        put("stableTrackKey", t.stableTrackKey)
                    }
                )
            }
        }
        prefs.edit().putString(KEY_SAVED_STREAM_TRACKS, arr.toString()).apply()
    }

    fun loadSavedStreamTracks(): Map<Long, Track> {
        val raw = prefs.getString(KEY_SAVED_STREAM_TRACKS, null) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(raw)
            val map = LinkedHashMap<Long, Track>(arr.length())
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optLong("id", 0L)
                val uri = o.optString("contentUri", "").trim()
                if (id == 0L || uri.isEmpty()) continue
                val art = o.optString("artworkUri", "").trim().ifBlank { null }
                map[id] = Track(
                    id = id,
                    title = o.optString("title", "Stream Track"),
                    artist = o.optString("artist", "Unknown Artist"),
                    album = o.optString("album", "Online Stream"),
                    durationMs = o.optLong("durationMs", 0L),
                    artworkUri = art,
                    contentUri = uri,
                    stableTrackKey = o.optString("stableTrackKey", "")
                )
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun getRadioTunerMode(): com.prathyushin.musicgallery.radio.RadioTunerMode {
        val raw = prefs.getString(KEY_RADIO_TUNER_MODE, null)
        return com.prathyushin.musicgallery.radio.RadioTunerMode.entries.firstOrNull { it.name == raw }
            ?: com.prathyushin.musicgallery.radio.RadioTunerMode.BLEND
    }

    fun setRadioTunerMode(mode: com.prathyushin.musicgallery.radio.RadioTunerMode) {
        prefs.edit().putString(KEY_RADIO_TUNER_MODE, mode.name).apply()
    }

    fun getShuffleAlgorithmMode(): com.prathyushin.musicgallery.radio.ShuffleAlgorithmMode {
        val raw = prefs.getString(KEY_SHUFFLE_ALGO_MODE, null)
        return com.prathyushin.musicgallery.radio.ShuffleAlgorithmMode.entries.firstOrNull { it.name == raw }
            ?: com.prathyushin.musicgallery.radio.ShuffleAlgorithmMode.FRESH_SHUFFLE
    }

    fun setShuffleAlgorithmMode(mode: com.prathyushin.musicgallery.radio.ShuffleAlgorithmMode) {
        prefs.edit().putString(KEY_SHUFFLE_ALGO_MODE, mode.name).apply()
    }

    fun isExtendWithHybridRadioEnabled(): Boolean = prefs.getBoolean(KEY_EXTEND_HYBRID_RADIO, false)
    fun setExtendWithHybridRadioEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_EXTEND_HYBRID_RADIO, enabled).apply()
    }

    fun isWifiOnlyHybridEnabled(): Boolean = prefs.getBoolean(KEY_WIFI_ONLY_HYBRID, true)
    fun setWifiOnlyHybridEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY_HYBRID, enabled).apply()
    }

    fun isOptInListeningRhythmEnabled(): Boolean = prefs.getBoolean(KEY_OPT_IN_RHYTHM, false)
    fun setOptInListeningRhythmEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_OPT_IN_RHYTHM, enabled).apply()
    }

    fun isColdStartVibeDismissed(): Boolean = prefs.getBoolean(KEY_COLD_START_VIBE_DISMISSED, false)
    fun setColdStartVibeDismissed(dismissed: Boolean) {
        prefs.edit().putBoolean(KEY_COLD_START_VIBE_DISMISSED, dismissed).apply()
    }

    fun getLastMoodCheckSession(): Int = prefs.getInt(KEY_LAST_MOOD_CHECK_SESSION, 0)
    fun setLastMoodCheckSession(sessionCount: Int) {
        prefs.edit().putInt(KEY_LAST_MOOD_CHECK_SESSION, sessionCount).apply()
    }

    fun recordOrganicAppOpen(nowMs: Long = System.currentTimeMillis()) {
        prefs.edit().putLong(KEY_LAST_ORGANIC_OPEN_MS, nowMs).apply()
    }

    fun getLastOrganicAppOpenMs(): Long = prefs.getLong(KEY_LAST_ORGANIC_OPEN_MS, 0L)

    companion object {
        private const val KEY_HOME_SECTION_ORDER = "custom_home_section_order"
        private const val KEY_SHOW_TRENDING_ONLINE = "custom_show_trending_online"
        private const val KEY_BLUETOOTH_AUTO_RESUME = "audio_bluetooth_auto_resume"
        private const val KEY_WAS_PLAYING_BEFORE_BT_DISCONNECT = "audio_was_playing_before_bt_disconnect"
        private const val KEY_SHOW_AUDIO_INFO = "ui_show_audio_info_now_playing"
        const val MODE_MUSIC = "MUSIC"
        const val MODE_PODCAST = "PODCAST"

        private const val PREFS_NAME = "music_gallery_session"
        private const val KEY_APP_MODE = "app_mode"
        private const val KEY_QUEUE_IDS = "music_queue_ids"
        private const val KEY_CURRENT_TRACK_ID = "music_current_track_id"
        private const val KEY_POSITION_MS = "music_position_ms"
        private const val KEY_SHUFFLE = "music_shuffle"
        private const val KEY_REPEAT = "music_repeat"
        private const val KEY_PODCAST_FEEDS = "podcast_feeds"
        private const val KEY_SEASON_PREF = "season_preference"
        private const val KEY_USER_NAME = "user_name"
        private const val KEY_USER_REGION = "user_region"
        private const val KEY_ONBOARDING_DONE = "onboarding_completed"
        private const val KEY_ACCENT_PRESET = "cust_accent"
        private const val KEY_LIGHT_MODE = "cust_light_mode"
        private const val KEY_SEASONAL_ENABLED = "cust_seasonal_enabled"
        private const val KEY_EXPERIENCE_MODE = "cust_experience_mode"
        private const val KEY_GLASS_SHADER_PRESET = "custom_glass_shader_preset"
        private const val KEY_GLASS_INTENSITY = "custom_glass_intensity"
        private const val KEY_ELASTIC_OVERSCROLL = "custom_elastic_overscroll"
        private const val KEY_SAVED_STREAM_TRACKS = "saved_stream_tracks_json"
        private const val KEY_TYPO_FAMILY = "cust_typo_family"
        private const val KEY_TYPO_EDITORIAL_SERIF = "cust_typo_editorial_serif"
        private const val KEY_TYPO_DISPLAY_WEIGHT = "cust_typo_display_weight"
        private const val KEY_TYPO_DISPLAY_WIDTH = "cust_typo_display_width"
        private const val KEY_TYPO_DISPLAY_GRADE = "cust_typo_display_grade"
        private const val KEY_TYPO_INTERFACE_WEIGHT_OFFSET = "cust_typo_interface_weight_offset"
        private const val KEY_TYPO_TABULAR_NUMERALS = "cust_typo_tabular_numerals"
        private const val KEY_BOTTOM_NAV_DESTINATIONS = "cust_bottom_nav_destinations"
        private const val KEY_BOTTOM_NAV_ICON_ONLY = "cust_bottom_nav_icon_only"
        private const val KEY_BOTTOM_NAV_CUSTOMIZED = "cust_bottom_nav_customized"
        private const val KEY_BOTTOM_NAV_STYLE = "cust_bottom_nav_style"
        private const val KEY_LISTENING_FOCUS = "core_loop_listening_focus"
        private const val KEY_WEEKLY_GOAL_MINUTES = "core_loop_weekly_goal_minutes"
        private const val KEY_COMPLETED_SESSIONS = "core_loop_completed_sessions"
        private const val KEY_DAILY_REMINDER_HOUR = "core_loop_daily_reminder_hour"
        private const val KEY_SMART_REMINDERS_ENABLED = "core_loop_smart_reminders_enabled"
        private const val KEY_SMART_REMINDERS_EXPLICIT_CHOICE = "core_loop_smart_reminders_explicit_choice"
        private const val KEY_NOTIF_PREFS_SCHEMA_VERSION = "notif_prefs_schema_version"
        private const val KEY_SMART_WEEKLY_BUDGET = "notif_smart_weekly_budget"
        private const val KEY_SMART_PAUSED_UNTIL_MS = "notif_smart_paused_until_ms"
        private const val NOTIF_PREFS_SCHEMA_VERSION = 2
        private const val KEY_LAST_ACTIVE_PLAY_MS = "core_loop_last_active_play_ms"
        private const val KEY_LAST_ENGAGEMENT_NOTIF_MS = "core_loop_last_engagement_notif_ms"
        private const val KEY_CUSTOM_UI_PROFILES = "design_lab_custom_profiles_json"
        private const val KEY_ACTIVE_UI_PROFILE_ID = "design_lab_active_profile_id"
        private const val KEY_UI_DESIGN_STYLE = "cust_ui_design_style"
        private const val KEY_SHOW_NERO_BARCODE_FOOTER = "cust_show_nero_barcode_footer"
        private const val KEY_CORNER_STYLE = "cust_corner"
        private const val KEY_COVER_STYLE = "cust_cover"
        private const val KEY_SCRUBBER_STYLE = "cust_scrubber"
        private const val KEY_SHOW_QUICK_PICKS = "cust_quick_picks"
        private const val KEY_SHOW_SMART_MIXES = "cust_smart_mixes"
        private const val KEY_SHOW_ALBUMS = "cust_albums"
        private const val KEY_SHOW_RECENT = "cust_recent"
        private const val KEY_LIVE_WEATHER_ENABLED = "live_weather_enabled"
        private const val KEY_WEATHER_CITY_ID = "weather_city_id"
        private const val KEY_LAST_WEATHER_SUMMARY = "last_weather_summary"
        private const val KEY_LAST_WEATHER_TEMP = "last_weather_temp"
        private const val KEY_LAST_WEATHER_CODE = "last_weather_code"
        private const val KEY_ALGO_MODE = "algo_radio_mode"
        private const val KEY_ALGO_DIVERSITY = "algo_diversity_window"
        private const val KEY_ALGO_AUTO_QUEUE = "algo_auto_queue"
        private const val KEY_ALGO_SKIP_LEARN = "algo_skip_learning"
        private const val KEY_ALGO_SMOOTH_FLOW = "algo_smooth_flow"
        private const val KEY_VOLUME_NORM = "audio_volume_norm"
        private const val KEY_HEADSET_AUTO_RESUME = "audio_headset_resume"
        private const val KEY_EXCLUDED_FOLDERS = "library_excluded_folders"
        private const val KEY_PINNED_MIXES = "home_pinned_mixes"
        private const val KEY_SKIP_SILENCE = "audio_skip_silence"
        private const val KEY_SHAKE_SKIP = "gesture_shake_skip"
        private const val KEY_LOCK_SCREEN_PLAYER = "lock_screen_player_enabled"
        private const val KEY_LOCK_SCREEN_AUTO_LAUNCH = "lock_screen_auto_launch_enabled"
        private const val KEY_RADIO_TUNER_MODE = "humane_radio_tuner_mode"
        private const val KEY_SHUFFLE_ALGO_MODE = "humane_shuffle_algo_mode"
        private const val KEY_EXTEND_HYBRID_RADIO = "humane_extend_hybrid_radio"
        private const val KEY_WIFI_ONLY_HYBRID = "humane_wifi_only_hybrid"
        private const val KEY_OPT_IN_RHYTHM = "humane_opt_in_rhythm"
        private const val KEY_COLD_START_VIBE_DISMISSED = "humane_cold_start_vibe_dismissed"
        private const val KEY_LAST_MOOD_CHECK_SESSION = "humane_last_mood_check_session"
        private const val KEY_LAST_ORGANIC_OPEN_MS = "humane_last_organic_open_ms"
        private const val KEY_LOCK_SCREEN_GLASS_TINT = "lock_screen_glass_tint"
        private const val KEY_AOD_GHOST_ART = "aod_ghost_art_enabled"
        private const val KEY_AOD_BATTERY_FLOOR = "aod_battery_floor_percent"
        private const val KEY_STANDBY_KEEP_BRIGHT = "standby_keep_bright"
        private const val KEY_STANDBY_RED_NIGHTSTAND = "standby_red_nightstand"
        private const val KEY_MUSIC_HAPTICS = "audio_music_haptics"
        private const val KEY_EXCLUDED_TASTE = "algo_excluded_taste_titles"
        private const val KEY_LAST_COLLECTION_TITLE = "last_collection_title"
        private const val KEY_LAST_COLLECTION_SUBTITLE = "last_collection_subtitle"
        private const val KEY_USER_BIO = "profile_user_bio"
    }
}
