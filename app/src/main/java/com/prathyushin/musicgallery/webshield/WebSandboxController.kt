package com.prathyushin.musicgallery.webshield

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.prathyushin.musicgallery.data.InputSanitizer
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * A website connected inside the app's shielded web sandbox section.
 */
data class SandboxedSite(
    val id: String,
    val title: String,
    val subtitle: String,
    val url: String,
    val shieldEnabled: Boolean = true,
    val customCosmeticSelectors: List<String> = emptyList()
)

/**
 * Live per-session statistics for the multi-layer shield.
 */
class ShieldSessionStats {
    val networkBlocked = AtomicInteger(0)
    val trackersStripped = AtomicInteger(0)
    val popupsBlocked = AtomicInteger(0)
    val cosmeticPasses = AtomicInteger(0)
    private val recentHosts = CopyOnWriteArrayList<String>()

    fun recordNetworkBlock(host: String?) {
        networkBlocked.incrementAndGet()
        if (!host.isNullOrBlank() && !recentHosts.contains(host)) {
            if (recentHosts.size >= 12) recentHosts.removeAt(0)
            recentHosts.add(host)
        }
    }

    fun recordTrackerStrip() {
        trackersStripped.incrementAndGet()
    }

    fun recordPopupBlock() {
        popupsBlocked.incrementAndGet()
    }

    fun recordCosmeticPass() {
        cosmeticPasses.incrementAndGet()
    }

    fun totalBlocked(): Int = networkBlocked.get() + trackersStripped.get() + popupsBlocked.get()

    fun recentBlockedHosts(): List<String> = recentHosts.toList()

    fun reset() {
        networkBlocked.set(0)
        trackersStripped.set(0)
        popupsBlocked.set(0)
        cosmeticPasses.set(0)
        recentHosts.clear()
    }
}

/**
 * Layer 4A: Navigation & redirect guard preventing unsafe schemes, ad click-trackers,
 * and unwanted pop-under redirects.
 */
object NavigationShield {
    sealed class NavAction {
        data class Allow(val cleanUrl: String) : NavAction()
        data class Block(val reason: String) : NavAction()
    }

    fun evaluateNavigation(
        targetUrl: String,
        currentPageUrl: String?,
        filterEngine: AdBlockFilterEngine,
        shieldEnabled: Boolean
    ): NavAction {
        val trimmed = targetUrl.trim()
        if (trimmed.isEmpty()) return NavAction.Block("empty_url")

        val lower = trimmed.lowercase()
        if (lower.startsWith("javascript:") || lower.startsWith("file:") ||
            lower.startsWith("content:") || lower.startsWith("intent:") ||
            lower.startsWith("data:")
        ) {
            return NavAction.Block("blocked_unsafe_scheme")
        }

        if (!InputSanitizer.isSafePublicHttpsUrl(trimmed)) {
            return NavAction.Block("requires_public_https")
        }

        if (shieldEnabled) {
            val decision = filterEngine.evaluate(trimmed, currentPageUrl)
            if (decision.blocked) {
                return NavAction.Block(decision.matchedRule ?: "blocked_ad_redirect")
            }
            val cleaned = filterEngine.stripTrackingParams(trimmed)
            return NavAction.Allow(cleaned)
        }

        return NavAction.Allow(trimmed)
    }
}

/**
 * Hardened Android WebViewClient uniting all 4 shield layers:
 * 1. Network sub-resource interception (`shouldInterceptRequest`)
 * 2. Navigation, pop-up & tracker-param guard (`shouldOverrideUrlLoading`)
 * 3. Cosmetic CSS/DOM & scriptlet injection (`onPageFinished`)
 * 4. Live blocked counters callback for Liquid Glass UI badge
 */
class HardenedSandboxWebViewClient(
    private val filterEngine: AdBlockFilterEngine,
    private val stats: ShieldSessionStats,
    private val isShieldEnabled: () -> Boolean,
    private val customSelectorsProvider: () -> List<String> = { emptyList() },
    private val onStatsChanged: () -> Unit = {},
    private val onLoadingChanged: (Boolean) -> Unit = {},
    private val onUrlChanged: (String) -> Unit = {}
) : WebViewClient() {

    @Volatile
    private var currentPageUrl: String? = null

    override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
        super.onPageStarted(view, url, favicon)
        if (!url.isNullOrBlank()) {
            currentPageUrl = url
            onUrlChanged(url)
        }
        onLoadingChanged(true)
        if (isShieldEnabled() && view != null) {
            view.evaluateJavascript(
                CosmeticAndScriptletShield.buildDocumentStartScript(customSelectorsProvider()),
                null
            )
        }
    }

    override fun shouldInterceptRequest(
        view: WebView?,
        request: WebResourceRequest?
    ): WebResourceResponse? {
        val url = request?.url?.toString() ?: return null
        if (!isShieldEnabled()) return null
        val decision = filterEngine.evaluate(url, currentPageUrl)
        if (decision.blocked) {
            stats.recordNetworkBlock(AdBlockFilterEngine.extractHost(url))
            onStatsChanged()
            return buildNoopRedirectResponse(decision.redirectResource)
        }
        return null
    }

    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
        val target = request?.url?.toString() ?: return true
        val shieldActive = isShieldEnabled()
        return when (val action = NavigationShield.evaluateNavigation(target, currentPageUrl, filterEngine, shieldActive)) {
            is NavigationShield.NavAction.Block -> {
                stats.recordPopupBlock()
                onStatsChanged()
                true
            }
            is NavigationShield.NavAction.Allow -> {
                if (action.cleanUrl != target) {
                    stats.recordTrackerStrip()
                    onStatsChanged()
                    view?.loadUrl(action.cleanUrl)
                    true
                } else {
                    false
                }
            }
        }
    }

    override fun onPageFinished(view: WebView?, url: String?) {
        super.onPageFinished(view, url)
        onLoadingChanged(false)
        if (!url.isNullOrBlank()) {
            currentPageUrl = url
            onUrlChanged(url)
        }
        if (isShieldEnabled() && view != null) {
            val host = url?.let { AdBlockFilterEngine.extractHost(it) }
            val script = CosmeticAndScriptletShield.buildInjectionScript(host, customSelectorsProvider())
            view.evaluateJavascript(script, null)
            stats.recordCosmeticPass()
            onStatsChanged()
        }
    }
    private fun buildNoopRedirectResponse(resource: RedirectResource): WebResourceResponse {
        return when (resource) {
            RedirectResource.NOOP_JS -> WebResourceResponse(
                "application/javascript",
                "utf-8",
                ByteArrayInputStream("(function(){})();".toByteArray(Charsets.UTF_8))
            )
            RedirectResource.NOOP_JSON -> WebResourceResponse(
                "application/json",
                "utf-8",
                ByteArrayInputStream("{}".toByteArray(Charsets.UTF_8))
            )
            RedirectResource.TRANSPARENT_GIF -> WebResourceResponse(
                "image/gif",
                null,
                ByteArrayInputStream(TRANSPARENT_1X1_GIF)
            )
            RedirectResource.EMPTY_TEXT, RedirectResource.NONE -> WebResourceResponse(
                "text/plain",
                "utf-8",
                ByteArrayInputStream(ByteArray(0))
            )
        }
    }

    companion object {
        // Valid 43-byte 1x1 transparent GIF (Brave adblock-resources 1x1.gif placeholder)
        private val TRANSPARENT_1X1_GIF = byteArrayOf(
            0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00, 0x01, 0x00,
            0x80.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            0x21, 0xF9.toByte(), 0x04, 0x01, 0x00, 0x00, 0x00, 0x00,
            0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
            0x02, 0x02, 0x44, 0x01, 0x00, 0x3B
        )
    }
}

/**
 * Configures an Android WebView as an isolated privacy sandbox while preserving
 * native touch, pinch-to-zoom, and smooth scrolling.
 */
/**
 * Specialized WebView for shielded background audio playback (YT Client & JioSaavn).
 *
 * Android's ViewRootImpl dispatches `onWindowVisibilityChanged(View.GONE)` when the Activity
 * is backgrounded (Home/Back/Recents) or the screen turns off, which instructs Chromium's
 * AwContents to suspend HTML5 `<video>` / `<audio>` playback regardless of JS visibility spoofs.
 * When [allowBackgroundPlayback] is true, this subclass keeps reporting `View.VISIBLE` so
 * audio continues uninterrupted with the screen off or app in the background; when paused/idle,
 * real visibility is forwarded so Chromium sleeps cleanly for battery and thermals.
 */
class BackgroundAudioWebView(context: Context) : WebView(context) {
    @Volatile
    var allowBackgroundPlayback: Boolean = true

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (allowBackgroundPlayback && visibility != View.VISIBLE) {
            super.onWindowVisibilityChanged(View.VISIBLE)
        } else {
            super.onWindowVisibilityChanged(visibility)
        }
    }

    fun keepAliveForBackgroundAudio() {
        allowBackgroundPlayback = true
        runCatching {
            super.onWindowVisibilityChanged(View.VISIBLE)
            onResume()
        }
    }
}

object WebSandboxHardener {

    @SuppressLint("SetJavaScriptEnabled")
    fun applySandboxSettings(webView: WebView) {
        val settings = webView.settings
        // Isolation & security hardening
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.javaScriptEnabled = true
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.setSupportMultipleWindows(false)
        settings.safeBrowsingEnabled = true
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        settings.domStorageEnabled = true

        // Smooth native touch, pinch-to-zoom & viewport scrolling
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true

        runCatching {
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(webView, false)
        }

        // Layer 2/3 (Brave Shields): inject main-world scriptlets at document-start BEFORE
        // YouTube/site scripts execute (json-prune, fetch/JSON.parse hooks, bg-play, inert-fix).
        runCatching {
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                WebViewCompat.addDocumentStartJavaScript(
                    webView,
                    CosmeticAndScriptletShield.buildDocumentStartScript(),
                    setOf("*")
                )
            }
        }
    }

    /**
     * Wipes cookies, DOM storage, form data, and disk cache for the sandboxed web view.
     */
    fun wipeSandboxSession(webView: WebView?) {
        runCatching {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        }
        runCatching { WebStorage.getInstance().deleteAllData() }
        runCatching {
            webView?.clearCache(true)
            webView?.clearHistory()
            webView?.clearFormData()
        }
    }
}

/**
 * Local persistence for connected websites in the Web Portals sandbox section.
 */
class SandboxedSiteStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadSites(): List<SandboxedSite> {
        val raw = prefs.getString(KEY_SITES_JSON, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id").trim()
                    val title = o.optString("title").trim()
                    val url = o.optString("url").trim()
                    if (id.isEmpty() || title.isEmpty() || !InputSanitizer.isSafePublicHttpsUrl(url)) continue
                    val selectorsArr = o.optJSONArray("selectors")
                    val selectors = buildList {
                        if (selectorsArr != null) {
                            for (j in 0 until selectorsArr.length()) {
                                selectorsArr.optString(j).trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                            }
                        }
                    }
                    add(
                        SandboxedSite(
                            id = id,
                            title = title,
                            subtitle = o.optString("subtitle", ""),
                            url = url,
                            shieldEnabled = o.optBoolean("shieldEnabled", true),
                            customCosmeticSelectors = selectors
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun saveSites(sites: List<SandboxedSite>) {
        val arr = JSONArray()
        sites.forEach { site ->
            arr.put(
                JSONObject().apply {
                    put("id", site.id)
                    put("title", site.title)
                    put("subtitle", site.subtitle)
                    put("url", site.url)
                    put("shieldEnabled", site.shieldEnabled)
                    put("selectors", JSONArray(site.customCosmeticSelectors))
                }
            )
        }
        prefs.edit().putString(KEY_SITES_JSON, arr.toString()).apply()
    }

    fun addSite(title: String, rawUrl: String, subtitle: String = ""): Result<SandboxedSite> {
        val cleanTitle = title.trim().take(48)
        val normalizedUrl = normalizeHttpsUrl(rawUrl)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Enter a website name"))
        if (!InputSanitizer.isSafePublicHttpsUrl(normalizedUrl)) {
            return Result.failure(IllegalArgumentException("Enter a valid public website address"))
        }
        val current = loadSites().toMutableList()
        val id = "site_${System.currentTimeMillis()}_${cleanTitle.lowercase().replace(Regex("[^a-z0-9]"), "").take(12)}"
        val site = SandboxedSite(
            id = id,
            title = cleanTitle,
            subtitle = subtitle.trim().ifBlank { AdBlockFilterEngine.extractHost(normalizedUrl).orEmpty() },
            url = normalizedUrl,
            shieldEnabled = true
        )
        current.add(site)
        saveSites(current)
        return Result.success(site)
    }

    fun removeSite(siteId: String) {
        saveSites(loadSites().filterNot { it.id == siteId })
    }

    fun setGlobalShieldEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_GLOBAL_SHIELD, enabled).apply()
    }

    fun isGlobalShieldEnabled(): Boolean = prefs.getBoolean(KEY_GLOBAL_SHIELD, true)

    companion object {
        private const val PREFS_NAME = "music_gallery_web_sandbox"
        private const val KEY_SITES_JSON = "connected_sites_v1"
        private const val KEY_GLOBAL_SHIELD = "global_shield_enabled"

        fun normalizeHttpsUrl(raw: String): String {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return ""
            return if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
                trimmed
            } else {
                "https://$trimmed"
            }
        }
    }
}
