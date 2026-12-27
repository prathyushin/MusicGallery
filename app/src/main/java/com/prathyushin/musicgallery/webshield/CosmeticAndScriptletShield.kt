package com.prathyushin.musicgallery.webshield

import java.util.Locale

/**
 * Layers 2 & 3: Cosmetic DOM/CSS filtering + lightweight anti-adblock / pop-under scriptlets.
 *
 * Collapses leftover ad boxes, sticky banners, and sponsored overlays after network blocking,
 * and re-applies cleanly via a throttled MutationObserver as the user scrolls.
 */
object CosmeticAndScriptletShield {

    private val GENERIC_AD_SELECTORS: List<String> = listOf(
        "ins.adsbygoogle",
        "iframe[src*='doubleclick']",
        "iframe[src*='googlesyndication']",
        "iframe[id^='google_ads_iframe']",
        "[id^='div-gpt-ad']",
        "[data-ad-slot]",
        "[data-ad-client]",
        "[data-google-query-id]",
        "[aria-label='Advertisement']",
        "[aria-label='Sponsored']",
        ".ad-container",
        ".ad-banner",
        ".ad-wrapper",
        ".ad-slot",
        ".adsbox",
        ".sponsored-content",
        ".taboola-container",
        "#taboola-below-article-thumbnails",
        ".OUTBRAIN",
        ".mgbox"
    )

    val YOUTUBE_COSMETIC_SELECTORS: List<String> = listOf(
        "ytm-promoted-sparkles-web-renderer",
        "ytm-companion-ad-renderer",
        "ytm-promoted-video-renderer",
        "ytm-ad-slot-renderer",
        "ytm-in-feed-ad-layout-renderer",
        "ad-slot-renderer",
        "ytd-ad-slot-renderer",
        "ytd-promoted-sparkles-web-renderer",
        ".ytp-ad-overlay-container",
        ".ytp-ad-module",
        ".video-ads",
        "ytmusic-mealbar-promo-renderer",
        "ytmusic-statement-banner-renderer",
        "ytm-mealbar-promo-renderer",
        "#masthead-ad"
    )

    private val siteSpecificSelectors = HashMap<String, List<String>>().apply {
        put("youtube.com", YOUTUBE_COSMETIC_SELECTORS)
        put("m.youtube.com", YOUTUBE_COSMETIC_SELECTORS)
        put("music.youtube.com", YOUTUBE_COSMETIC_SELECTORS)
    }

    fun registerSiteSelectors(host: String, selectors: List<String>) {
        val cleanHost = AdBlockFilterEngine.normalizeHost(host) ?: return
        val cleanSelectors = selectors.map { it.trim() }.filter { it.isNotEmpty() && !it.contains("}") }
        if (cleanSelectors.isNotEmpty()) {
            siteSpecificSelectors[cleanHost] = cleanSelectors
        }
    }

    fun selectorsForHost(host: String?, extraSelectors: List<String> = emptyList()): List<String> {
        val norm = AdBlockFilterEngine.normalizeHost(host)
        val siteRules = if (norm != null) {
            siteSpecificSelectors.entries
                .filter { (k, _) -> norm == k || norm.endsWith(".$k") }
                .flatMap { it.value }
        } else {
            emptyList()
        }
        return (GENERIC_AD_SELECTORS + siteRules + extraSelectors)
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.contains("}") && !it.contains("`") }
            .distinct()
    }

    /**
     * Builds an idempotent, safe JavaScript snippet that:
     * 1. Injects a compact cosmetic stylesheet hiding ad containers.
     * 2. Installs a lightweight MutationObserver so dynamically-loaded scroll ads stay collapsed.
     * 3. Neuters common pop-under & anti-adblock checks without breaking normal scrolling/taps.
     */
    fun buildInjectionScript(host: String?, extraSelectors: List<String> = emptyList()): String {
        val selectors = selectorsForHost(host, extraSelectors)
        val cssBody = selectors.joinToString(",") + "{display:none!important;visibility:hidden!important;height:0!important;min-height:0!important;overflow:hidden!important;pointer-events:none!important;}"
        val escapedCss = cssBody
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "")
            .replace("\r", "")

        return """
            (function() {
              try {
                window.canRunAds = true;
                window.isAdBlockActive = false;
                if (!window.__mgShieldOpenPatched) {
                  window.__mgShieldOpenPatched = true;
                  var origOpen = window.open;
                  window.open = function(u) {
                    if (!u || String(u).toLowerCase().indexOf('about:blank') === 0) return null;
                    return origOpen ? origOpen.apply(window, arguments) : null;
                  };
                }
                var styleId = '__mg_web_shield_css';
                if (!document.getElementById(styleId)) {
                  var st = document.createElement('style');
                  st.id = styleId;
                  st.type = 'text/css';
                  st.appendChild(document.createTextNode('$escapedCss'));
                  (document.head || document.documentElement).appendChild(st);
                }
                if (!window.__mgShieldObserver && typeof MutationObserver !== 'undefined') {
                  var scheduled = false;
                  var sweep = function() {
                    scheduled = false;
                    var frames = document.querySelectorAll('iframe[src*="doubleclick"],iframe[src*="googlesyndication"],ins.adsbygoogle');
                    for (var i = 0; i < frames.length; i++) {
                      frames[i].style.setProperty('display', 'none', 'important');
                    }
                  };
                  window.__mgShieldObserver = new MutationObserver(function() {
                    if (!scheduled) {
                      scheduled = true;
                      setTimeout(sweep, 250);
                    }
                  });
                  window.__mgShieldObserver.observe(document.documentElement || document.body, { childList: true, subtree: true });
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }
}
