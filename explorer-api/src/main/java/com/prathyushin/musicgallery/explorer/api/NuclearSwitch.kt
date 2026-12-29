package com.prathyushin.musicgallery.explorer.api

import android.content.Context

/**
 * Master Nuclear Switch for all YouTube / YT Client / YouTube Music services.
 *
 * Flip [YT_CLIENT_NUCLEAR_OFF] to `true` right before a clean release (e.g. Music Gallery 7.0.0 Ultima)
 * to completely disable and hide:
 * - YT Client hidden WebView engines & playback bridge
 * - All Innertube / YouTube Music catalog, podcast, Up Next, and search-suggestion network calls
 * - YT Explorer tabs, YT Podcasts, and YT Search integrations
 * - All YT Settings toggles, Zero-Login Import, and Streaming Self-Heal rows (users cannot re-enable it)
 *
 * IMPORTANT: Keep [YT_CLIENT_NUCLEAR_OFF] = false during active development until explicitly armed
 * for release.
 */
object NuclearSwitch {
    /**
     * Compile-time master switch.
     * - `false` (DISARMED): Normal behavior; YT Client follows plugin availability & feature flags.
     * - `true`  (ARMED): Hard-kills every YT Client UI surface, WebView engine, and network call.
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
}
