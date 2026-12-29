package com.prathyushin.musicgallery.explorer.api

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Single source of truth for enabling or killing the isolated YouTube Explorer module.
 * Default is OFF. Both [NuclearSwitch] and a remote kill switch always override the local user preference.
 */
object ExplorerFeatureFlags {
    private const val PREFS_NAME = "mg_explorer_feature_flags"
    private const val KEY_YT_LOCAL_ENABLED = "youtube_explorer_enabled"
    private const val KEY_YT_REMOTE_KILLED = "youtube_explorer_remote_killed"
    private const val KEY_YT_WARNING_ACK = "youtube_explorer_warning_ack"

    private val _youtubeEnabled = MutableStateFlow(false)
    val youtubeEnabled: StateFlow<Boolean> = _youtubeEnabled.asStateFlow()

    fun syncFromPrefs(context: Context, defaultEnabled: Boolean = false): Boolean {
        val enabled = isYoutubeExplorerEnabled(context, defaultEnabled = defaultEnabled)
        _youtubeEnabled.value = enabled
        return enabled
    }

    fun isYoutubeExplorerEnabled(context: Context, defaultEnabled: Boolean = false): Boolean {
        if (NuclearSwitch.isArmed(context)) return false
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val remoteKilled = prefs.getBoolean(KEY_YT_REMOTE_KILLED, false)
        if (remoteKilled) return false
        return if (prefs.contains(KEY_YT_LOCAL_ENABLED)) {
            prefs.getBoolean(KEY_YT_LOCAL_ENABLED, defaultEnabled)
        } else {
            defaultEnabled
        }
    }

    fun isRemoteKillSwitchActive(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_YT_REMOTE_KILLED, false)
    }

    fun setYoutubeExplorerEnabled(context: Context, enabled: Boolean) {
        if (NuclearSwitch.isArmed(context)) {
            _youtubeEnabled.value = false
            return
        }
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_YT_LOCAL_ENABLED, enabled).apply()
        _youtubeEnabled.value = isYoutubeExplorerEnabled(context)
    }

    fun setRemoteKillSwitch(context: Context, killed: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_YT_REMOTE_KILLED, killed).apply()
        _youtubeEnabled.value = isYoutubeExplorerEnabled(context)
    }

    fun hasAcknowledgedWarning(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_YT_WARNING_ACK, false)
    }

    fun setWarningAcknowledged(context: Context, acknowledged: Boolean) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(KEY_YT_WARNING_ACK, acknowledged).apply()
    }
}
