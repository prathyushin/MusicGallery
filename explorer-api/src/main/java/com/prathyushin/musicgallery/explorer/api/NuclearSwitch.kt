package com.prathyushin.musicgallery.explorer.api

import android.content.Context

/**
 * Master Nuclear Switch for all third-party web-sandboxed music engines
 * (YouTube / YT Client / YouTube Music AND JioSaavn Brave-Shielded Sandbox).
 *
 * Flip [YT_CLIENT_NUCLEAR_OFF] to `true` right before a clean release (e.g. Music Gallery 7.0.0 Ultima)
 * to completely disable and hide:
 * - YT Client & JioSaavn hidden WebView engines & playback bridges
 * - All Innertube / YouTube Music & JioSaavn catalog, charts, playlists, podcast, Up Next, and search network calls
 * - YT & JioSaavn Explorer tabs, YT Podcasts, and Search integrations
 * - All YT & JioSaavn Settings toggles, Zero-Login Import, and Streaming Self-Heal rows (users cannot re-enable them)
 *
 * IMPORTANT: Keep [YT_CLIENT_NUCLEAR_OFF] = false during active development until explicitly armed
 * for release.
 */
object NuclearSwitch {
    /**
     * Compile-time master switch.
     * - `false` (DISARMED): Normal behavior; YT Client & JioSaavn follow plugin availability & feature flags.
     * - `true`  (ARMED): Hard-kills every YT Client & JioSaavn UI surface, WebView engine, and network call.
     */
    const val YT_CLIENT_NUCLEAR_OFF: Boolean = false

    /**
     * Test-only runtime override so unit tests can verify both ARMED (`true`) and DISARMED (`false`)
     * paths without mutating [YT_CLIENT_NUCLEAR_OFF]. Must always be reset to `null` in `@After`.
     */
    @Volatile
    var runtimeOverrideForTesting: Boolean? = null

    /**
     * Returns `true` when the Nuclear Switch is ARMED via:
     * 1. [runtimeOverrideForTesting] == `true` (unit tests), OR
     * 2. [YT_CLIENT_NUCLEAR_OFF] == `true` (compile-time release kill), OR
     * 3. Remote kill switch persisted in [ExplorerFeatureFlags] (when [context] is supplied).
     */
    fun isArmed(context: Context? = null): Boolean {
        val testOverride = runtimeOverrideForTesting
        if (testOverride != null) return testOverride
        if (YT_CLIENT_NUCLEAR_OFF) return true
        if (context != null && ExplorerFeatureFlags.isRemoteKillSwitchActive(context)) return true
        return false
    }

    /**
     * Authoritative gate for whether any YT Client / YouTube Music feature may run.
     */
    fun isYtClientAllowed(context: Context, defaultEnabled: Boolean = false): Boolean {
        if (isArmed(context)) return false
        return ExplorerFeatureFlags.isYoutubeExplorerEnabled(context, defaultEnabled = defaultEnabled)
    }

    /**
     * Authoritative gate for whether any JioSaavn Brave-Shielded Sandbox feature may run.
     * Connected directly to the same Master Nuclear Switch as YT Client.
     */
    fun isJioSaavnAllowed(context: Context, defaultEnabled: Boolean = true): Boolean {
        if (isArmed(context)) return false
        return ExplorerFeatureFlags.isJioSaavnExplorerEnabled(context, defaultEnabled = defaultEnabled)
    }
}
