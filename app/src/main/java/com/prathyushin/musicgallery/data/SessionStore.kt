package com.prathyushin.musicgallery.data

import android.content.Context

data class RestoredMusicSession(
    val queueIds: List<Long>,
    val currentTrackId: Long?,
    val positionMs: Long,
    val shuffleEnabled: Boolean,
    val repeatMode: Int
)

enum class UserRegion(val label: String, val subtitle: String) {
    GLOBAL("Global", "Standard 4-season weather & holidays"),
    INDIA_KERALA("India (Kerala)", "Kerala monsoons, Vishu, Onam & Indian festivals")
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

    fun getUserRegion(): UserRegion {
        val raw = prefs.getString(KEY_USER_REGION, UserRegion.GLOBAL.name)
        return runCatching { UserRegion.valueOf(raw ?: UserRegion.GLOBAL.name) }
            .getOrDefault(UserRegion.GLOBAL)
    }

    fun saveSeasonPreference(prefName: String) {
        prefs.edit().putString(KEY_SEASON_PREF, prefName).apply()
    }

    fun getSeasonPreference(): String = prefs.getString(KEY_SEASON_PREF, "AUTO") ?: "AUTO"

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

    companion object {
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
    }
}
