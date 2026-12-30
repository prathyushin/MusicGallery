package com.prathyushin.musicgallery.webshield

/**
 * Layer 2 & 3 (Brave Shields-style):
 *  - Early `document-start` main-world scriptlet injection (JSON pruning for YouTube/YT Music
 *    `fetch()`, `JSON.parse`, `ytInitialPlayerResponse`, `JSON.stringify` inbound pruning,
 *    Page Visibility background-play guard, and `[inert]` freeze recovery).
 *  - Cosmetic CSS & procedural DOM filtering + SSAI ad-bleed auto-skipper.
 */
object CosmeticAndScriptletShield {

    /**
     * Curated generic cosmetic selectors modeled after EasyList + Brave default cosmetic rules.
     */
    val GENERIC_COSMETIC_SELECTORS: List<String> = listOf(
        "ins.adsbygoogle",
        ".adsbygoogle",
        "[id^=\"google_ads_iframe\"]",
        "[id^=\"div-gpt-ad\"]",
        "[data-ad-slot]",
        "[data-ad-client]",
        "[data-google-query-id]",
        "iframe[src*=\"doubleclick.net\"]",
        "iframe[src*=\"googlesyndication.com\"]",
        "iframe[src*=\"taboola.com\"]",
        "iframe[src*=\"outbrain.com\"]",
        ".taboola-container",
        "#taboola-below-article-thumbnails",
        ".OUTBRAIN",
        ".ad-banner",
        ".ad-container",
        ".ad-wrapper",
        ".sponsored-content",
        ".sponsored-post",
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
        "ytd-display-ad-renderer",
        "ytd-in-feed-ad-layout-renderer",
        "ytd-action-companion-ad-renderer",
        ".ytp-ad-overlay-container",
        ".ytp-ad-module",
        ".ytp-ad-player-overlay",
        ".ytp-ad-image-overlay",
        ".video-ads",
        "#player-ads",
        "#masthead-ad",
        "ytmusic-mealbar-promo-renderer",
        "ytmusic-statement-banner-renderer",
        "ytm-mealbar-promo-renderer",
        "ytmusic-popup-container tp-yt-paper-dialog",
        "ytd-enforcement-message-view-model",
        "ytmusic-enforcement-message-view-model",
        ".ytp-paid-content-overlay"
    )


    val JIOSAAVN_COSMETIC_SELECTORS: List<String> = listOf(
        ".c-banner--pro",
        ".c-promo",
        ".c-upsell",
        ".o-banner",
        "[class*=\"pro-upsell\"]",
        "[class*=\"go-pro\"]",
        "[class*=\"app-download\"]",
        "[class*=\"ad-slot\"]",
        "[id*=\"jiosaavn-ad\"]",
        "[data-testid=\"pro-banner\"]",
        "[data-testid=\"ad-banner\"]",
        ".c-modal--login",
        ".c-modal--upsell",
        ".c-ad"
    )

    private val siteSpecificSelectors = HashMap<String, List<String>>().apply {
        put("youtube.com", YOUTUBE_COSMETIC_SELECTORS)
        put("www.youtube.com", YOUTUBE_COSMETIC_SELECTORS)
        put("m.youtube.com", YOUTUBE_COSMETIC_SELECTORS)
        put("music.youtube.com", YOUTUBE_COSMETIC_SELECTORS)
        put("jiosaavn.com", JIOSAAVN_COSMETIC_SELECTORS)
        put("www.jiosaavn.com", JIOSAAVN_COSMETIC_SELECTORS)
        put("m.jiosaavn.com", JIOSAAVN_COSMETIC_SELECTORS)
    }

    fun registerSiteSelectors(host: String, selectors: List<String>) {
        val cleanHost = AdBlockFilterEngine.normalizeHost(host) ?: return
        val sanitized = selectors.mapNotNull { sanitizeCssSelector(it) }
        if (sanitized.isNotEmpty()) {
            siteSpecificSelectors[cleanHost] = sanitized
        }
    }

    fun selectorsForHost(host: String?, extraSelectors: List<String> = emptyList()): List<String> {
        val out = LinkedHashSet<String>(GENERIC_COSMETIC_SELECTORS)
        val cleanHost = host?.let { AdBlockFilterEngine.normalizeHost(it) }
        if (cleanHost != null) {
            siteSpecificSelectors[cleanHost]?.let { out.addAll(it) }
            val parts = cleanHost.split('.')
            if (parts.size > 2) {
                val root = parts.takeLast(2).joinToString(".")
                siteSpecificSelectors[root]?.let { out.addAll(it) }
            }
        }
        extraSelectors.mapNotNull { sanitizeCssSelector(it) }.forEach { out.add(it) }
        return out.toList()
    }

    fun sanitizeCssSelector(raw: String): String? {
        val s = raw.trim()
        if (s.isEmpty() || s.length > 160) return null
        if (s.contains('{') || s.contains('}') || s.contains(';') ||
            s.contains('<') || s.contains('>') || s.contains("javascript:", ignoreCase = true)
        ) {
            return null
        }
        return s
    }

    /**
     * Document-start main-world scriptlet modeled directly on Brave Shields + uAssets:
     * - Top-frame guard (`window !== window.top`) to avoid sandboxed iframe spam
     * - `json-prune` on `window.ytInitialPlayerResponse`, `JSON.parse`, and `fetch()` responses
     *   (pruning `adPlacements`, `playerAds`, `adSlots`, `adBreakParams` while preserving
     *   `adBreakHeartbeatParams` so playback never stalls)
     * - `trusted-prune-inbound-object` on `JSON.stringify` (`context.client.configInfo.appInstallData`)
     * - Background playback Page Visibility countermeasure + `paused-mode` removal
     * - Mobile `[inert]` freeze recovery + SSAI `.ad-showing` auto-skipper fallback
     */
    fun buildDocumentStartScript(extraSelectors: List<String> = emptyList()): String {
        val allSelectors = (GENERIC_COSMETIC_SELECTORS + YOUTUBE_COSMETIC_SELECTORS +
            extraSelectors.mapNotNull { sanitizeCssSelector(it) }).distinct()
        val cssRule = allSelectors.joinToString(", ") +
            " { display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; max-height: 0 !important; opacity: 0 !important; pointer-events: none !important; }"
        val escapedCss = cssRule
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", " ")

        return """
            (function() {
              'use strict';
              if (window !== window.top) return;
              if (window.__mgBraveShieldStart) return;
              window.__mgBraveShieldStart = true;

              var host = (location && location.hostname) ? location.hostname.toLowerCase() : '';
              var isYT = host === 'youtube.com' || host.endsWith('.youtube.com');

              // 1. Recursive JSON pruner (Brave / uAssets json-prune)
              // Strips ad keys while preserving adBreakHeartbeatParams to prevent heartbeat stalls.
              function pruneAds(obj, depth) {
                if (!obj || typeof obj !== 'object' || depth > 8) return obj;
                if (Array.isArray(obj)) {
                  for (var i = 0; i < obj.length; i++) {
                    pruneAds(obj[i], depth + 1);
                  }
                  return obj;
                }
                if (Object.prototype.hasOwnProperty.call(obj, 'adPlacements')) {
                  obj.adPlacements = [];
                }
                if (Object.prototype.hasOwnProperty.call(obj, 'playerAds')) {
                  obj.playerAds = [];
                }
                if (Object.prototype.hasOwnProperty.call(obj, 'adSlots')) {
                  obj.adSlots = [];
                }
                if (Object.prototype.hasOwnProperty.call(obj, 'adBreakParams')) {
                  delete obj.adBreakParams;
                }
                if (obj.playerResponse && typeof obj.playerResponse === 'object') {
                  pruneAds(obj.playerResponse, depth + 1);
                }
                if (obj.response && typeof obj.response === 'object') {
                  pruneAds(obj.response, depth + 1);
                }
                return obj;
              }

              if (isYT) {
                // 2. Bootstrap trap on window.ytInitialPlayerResponse
                try {
                  var _ytInitPlayer = window.ytInitialPlayerResponse;
                  if (_ytInitPlayer) pruneAds(_ytInitPlayer, 0);
                  Object.defineProperty(window, 'ytInitialPlayerResponse', {
                    configurable: true,
                    get: function() { return _ytInitPlayer; },
                    set: function(val) { _ytInitPlayer = pruneAds(val, 0); }
                  });
                } catch (e) {}

                // 3. json-prune-fetch-response on /youtubei/v1/player, /next, /browse, /watch
                try {
                  var origFetch = window.fetch;
                  if (typeof origFetch === 'function') {
                    window.fetch = function(input, init) {
                      var urlStr = '';
                      try {
                        urlStr = (typeof input === 'string') ? input : (input && input.url ? input.url : '');
                      } catch (e) {}
                      var isPlayerReq = /\/youtubei\/v1\/(player|get_watch)/.test(urlStr);
                      var shouldPrune = isPlayerReq || /\/youtubei\/v1\/(next|browse)|\/watch\?|\/playlist\?/.test(urlStr);
                      // Brave #56550 & trusted-prune-inbound-object: clean inbound player JSON body for non-Premium sessions
                      if (isPlayerReq && init && typeof init.body === 'string' && init.body.charAt(0) === '{') {
                        try {
                          var isPremium = !!(window.ytInitialData && JSON.stringify(window.ytInitialData.topbar || '').indexOf('YOUTUBE_PREMIUM_LOGO') !== -1);
                          if (!isPremium) {
                            var reqBody = JSON.parse(init.body);
                            if (reqBody && reqBody.context && reqBody.context.client && reqBody.context.client.configInfo) {
                              delete reqBody.context.client.configInfo.appInstallData;
                            }
                            if (reqBody && !reqBody.params) {
                              reqBody.params = 'eAFgAQ';
                            }
                            init = Object.assign({}, init, { body: JSON.stringify(reqBody) });
                          }
                        } catch (e) {}
                      }
                      var p = origFetch.call(this, input, init);
                      if (!shouldPrune) return p;
                      return p.then(function(resp) {
                        try {
                          var ct = (resp.headers && resp.headers.get('content-type')) || '';
                          if (ct.indexOf('json') === -1) return resp;
                          return resp.clone().text().then(function(txt) {
                            if (!txt || (txt.indexOf('adPlacements') === -1 && txt.indexOf('playerAds') === -1 && txt.indexOf('adSlots') === -1)) {
                              return resp;
                            }
                            var parsed = JSON.parse(txt);
                            pruneAds(parsed, 0);
                            var headers = new Headers(resp.headers);
                            headers.delete('content-length');
                            return new Response(JSON.stringify(parsed), {
                              status: resp.status,
                              statusText: resp.statusText,
                              headers: headers
                            });
                          }).catch(function() { return resp; });
                        } catch (e) {
                          return resp;
                        }
                      });
                    };
                  }
                } catch (e) {}

                // 4. JSON.parse pruner for inline/XHR player payloads
                try {
                  var origParse = JSON.parse;
                  JSON.parse = function(text, reviver) {
                    var res = origParse.call(this, text, reviver);
                    if (res && typeof res === 'object' &&
                        (res.adPlacements || res.playerAds || res.adSlots ||
                         (res.playerResponse && (res.playerResponse.adPlacements || res.playerResponse.playerAds)))) {
                      pruneAds(res, 0);
                    }
                    return res;
                  };
                } catch (e) {}

                // 5. trusted-prune-inbound-object on JSON.stringify
                try {
                  var origStringify = JSON.stringify;
                  JSON.stringify = function(val, replacer, space) {
                    try {
                      if (val && typeof val === 'object' && val.context && val.context.client &&
                          val.context.client.configInfo && val.context.client.configInfo.appInstallData) {
                        delete val.context.client.configInfo.appInstallData;
                      }
                    } catch (e) {}
                    return origStringify.call(this, val, replacer, space);
                  };
                } catch (e) {}

              }

              // 6. Universal Background Playback Page Visibility countermeasure (YT Client + JioSaavn + Web Portals)
              // Runs for ALL sandboxed media sites (not just YouTube) so screen-off & app-background never pause audio.
              try {
                Object.defineProperty(document, 'hidden', { configurable: true, get: function() { return false; } });
                Object.defineProperty(document, 'webkitHidden', { configurable: true, get: function() { return false; } });
                Object.defineProperty(document, 'visibilityState', { configurable: true, get: function() { return 'visible'; } });
                Object.defineProperty(document, 'webkitVisibilityState', { configurable: true, get: function() { return 'visible'; } });
                document.hasFocus = function() { return true; };
                try { Object.defineProperty(document, 'onvisibilitychange', { configurable: true, get: function() { return null; }, set: function() {} }); } catch (e2) {}
                try { Object.defineProperty(window, 'onpagehide', { configurable: true, get: function() { return null; }, set: function() {} }); } catch (e2) {}
                try { Object.defineProperty(window, 'onblur', { configurable: true, get: function() { return null; }, set: function() {} }); } catch (e2) {}
                var origAddDocListener = document.addEventListener.bind(document);
                document.addEventListener = function(type, listener, options) {
                  if (type === 'visibilitychange' || type === 'webkitvisibilitychange' || type === 'pagehide' || type === 'freeze' || type === 'blur') return;
                  return origAddDocListener(type, listener, options);
                };
                var origAddWinListener = window.addEventListener.bind(window);
                window.addEventListener = function(type, listener, options) {
                  if (type === 'visibilitychange' || type === 'webkitvisibilitychange' || type === 'pagehide' || type === 'freeze' || type === 'blur') return;
                  return origAddWinListener(type, listener, options);
                };
              } catch (e) {}

              // 7. Inject cosmetic stylesheet & runtime DOM / SSAI guard once DOM is ready
              function installDomShield() {
                try {
                  if (!document.getElementById('mg-shield-css') && (document.head || document.documentElement)) {
                    var style = document.createElement('style');
                    style.id = 'mg-shield-css';
                    style.type = 'text/css';
                    style.appendChild(document.createTextNode('$escapedCss'));
                    (document.head || document.documentElement).appendChild(style);
                  }
                } catch (e) {}

                if (!isYT) return;

                function sweepYouTubeDom() {
                  try {
                    // Mobile [inert] freeze fix (AdGuardFilters#216521)
                    var inerts = document.querySelectorAll('[inert]');
                    for (var i = 0; i < inerts.length; i++) {
                      inerts[i].removeAttribute('inert');
                    }
                    // Remove paused-mode class on m.youtube.com
                    var paused = document.querySelectorAll('.paused-mode');
                    for (var j = 0; j < paused.length; j++) {
                      paused[j].classList.remove('paused-mode');
                    }
                    // Procedural hiding for "Experiencing interruptions?" snackbar & premium upsell dialogs
                    var snacks = document.querySelectorAll('.ytSnackbarContainerHost, tp-yt-paper-toast');
                    for (var s = 0; s < snacks.length; s++) {
                      var t = snacks[s].textContent || '';
                      if (t.indexOf('Experiencing interruptions') !== -1 || t.indexOf('Ad blockers') !== -1) {
                        snacks[s].style.setProperty('display', 'none', 'important');
                      }
                    }
                    // SSAI bleed auto-skipper with clean unmute recovery once ad clears
                    var player = document.querySelector('.html5-video-player');
                    var video = player ? player.querySelector('video') : document.querySelector('video');
                    if (player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting'))) {
                      if (video) {
                        if (!video.muted) {
                          window.__mgMutedForAd = true;
                          video.muted = true;
                        }
                        if (isFinite(video.duration) && video.duration > 0 && video.currentTime < video.duration - 0.1) {
                          video.currentTime = video.duration;
                        }
                      }
                      var skipBtn = document.querySelector('.ytp-ad-skip-button, .ytp-skip-ad-button, .ytp-ad-skip-button-modern, .ytp-ad-overlay-close-button');
                      if (skipBtn) skipBtn.click();
                    } else if (window.__mgMutedForAd && video) {
                      video.muted = false;
                      window.__mgMutedForAd = false;
                    }
                  } catch (e) {}
                }

                sweepYouTubeDom();
                if (!window.__mgYtDomTimer) {
                  window.__mgYtDomTimer = setInterval(sweepYouTubeDom, 350);
                }
              }

              if (document.readyState === 'loading') {
                document.addEventListener('DOMContentLoaded', installDomShield, { once: true });
              } else {
                installDomShield();
              }
            })();
        """.trimIndent()
    }

    /**
     * Defense-in-depth post-load cosmetic + scriptlet injection (runs on `onPageFinished`
     * and supports any custom connected website).
     */
    fun buildInjectionScript(host: String?, extraSelectors: List<String> = emptyList()): String {
        val selectors = selectorsForHost(host, extraSelectors)
        val cssRule = selectors.joinToString(", ") +
            " { display: none !important; visibility: hidden !important; height: 0 !important; min-height: 0 !important; max-height: 0 !important; opacity: 0 !important; pointer-events: none !important; }"
        val escapedCss = cssRule
            .replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", " ")

        return """
            (function() {
              try {
                if (window !== window.top) return;
                if (!document.getElementById('mg-shield-css')) {
                  var style = document.createElement('style');
                  style.id = 'mg-shield-css';
                  style.type = 'text/css';
                  style.appendChild(document.createTextNode('$escapedCss'));
                  (document.head || document.documentElement).appendChild(style);
                }
                if (!window.__mgShieldActive) {
                  window.__mgShieldActive = true;
                  var origOpen = window.open;
                  window.open = function(url, name, specs) {
                    if (!url || typeof url !== 'string') return null;
                    if (url.indexOf('doubleclick') !== -1 || url.indexOf('googlesyndication') !== -1 || url.indexOf('popads') !== -1) {
                      return null;
                    }
                    return origOpen ? origOpen.call(window, url, name, specs) : null;
                  };
                  try {
                    Object.defineProperty(window, 'canRunAds', { value: true, configurable: true });
                    Object.defineProperty(window, 'isAdBlockActive', { value: false, configurable: true });
                  } catch (e) {}
                  if (typeof MutationObserver !== 'undefined' && document.documentElement) {
                    var obs = new MutationObserver(function() {
                      if (!document.getElementById('mg-shield-css') && document.head) {
                        var st = document.createElement('style');
                        st.id = 'mg-shield-css';
                        st.type = 'text/css';
                        st.appendChild(document.createTextNode('$escapedCss'));
                        document.head.appendChild(st);
                      }
                    });
                    obs.observe(document.documentElement, { childList: true, subtree: true });
                  }
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }
}
