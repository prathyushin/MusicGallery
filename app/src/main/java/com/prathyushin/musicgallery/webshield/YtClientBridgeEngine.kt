package com.prathyushin.musicgallery.webshield

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/**
 * A song/track item surfaced from the official YouTube Music web client inside
 * our Brave-Shielded sandbox so it can be rendered as a native Liquid Glass card.
 */
data class YtClientTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val durationText: String = "",
    val durationSec: Int = 0
)

/**
 * Live playback state mirrored from the official Brave-Shielded web audio engine
 * into MusicGallery's native Liquid Glass mini-player.
 */
data class YtPlaybackState(
    val currentTrack: YtClientTrack? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val currentSec: Double = 0.0,
    val durationSec: Double = 0.0
)

/**
 * Bridge helpers between MusicGallery's native Liquid Glass Explore UI and
 * the Brave-Shielded official `music.youtube.com` WebView engine.
 */
object YtClientDomBridge {

    fun buildSearchUrl(query: String, quickFilterLabel: String): String {
        val clean = query.trim()
        val effectiveQuery = if (clean.isNotEmpty()) {
            clean
        } else {
            when (quickFilterLabel.trim().lowercase()) {
                "trending", "" -> "top trending hit songs"
                "malayalam" -> "Malayalam hit songs"
                "hindi" -> "Hindi Bollywood hit songs"
                "tamil" -> "Tamil hit songs"
                "telugu" -> "Telugu hit songs"
                "english" -> "English pop hit songs"
                else -> "${quickFilterLabel.trim()} songs"
            }
        }
        val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
        return "https://music.youtube.com/search?q=$encoded"
    }

    fun buildWatchUrl(videoId: String): String {
        val safeId = videoId.trim().replace(Regex("[^A-Za-z0-9_-]"), "")
        return "https://music.youtube.com/watch?v=$safeId"
    }

    /**
     * Extracts song items from the currently loaded official `music.youtube.com` page
     * (combining rendered `ytmusic-*` DOM nodes and `window.ytInitialData`), filtering out
     * short clips under 60 seconds when duration metadata is present.
     */
    fun buildCatalogExtractorJs(): String = """
        (function() {
          try {
            var seen = {};
            var results = [];

            function parseDurSec(txt) {
              if (!txt) return 0;
              var m = String(txt).match(/(\d+):(\d{2})(?::(\d{2}))?/);
              if (!m) return 0;
              if (m[3]) return parseInt(m[1], 10) * 3600 + parseInt(m[2], 10) * 60 + parseInt(m[3], 10);
              return parseInt(m[1], 10) * 60 + parseInt(m[2], 10);
            }

            function addItem(vid, title, artist, thumb, durTxt) {
              if (!vid || vid.length < 8 || seen[vid]) return;
              var cleanTitle = (title || '').replace(/\s+/g, ' ').trim();
              if (!cleanTitle || cleanTitle.length < 2) return;
              var sec = parseDurSec(durTxt);
              if (sec > 0 && sec < 60) return; // Skip short clips < 60s
              seen[vid] = true;
              var art = (thumb || '').trim();
              if (!art) art = 'https://i.ytimg.com/vi/' + vid + '/hqdefault.jpg';
              results.push({
                videoId: vid,
                title: cleanTitle,
                artist: (artist || 'YouTube Music').replace(/\s+/g, ' ').trim(),
                artworkUrl: art,
                durationText: (durTxt || '').trim(),
                durationSec: sec
              });
            }

            // 1. Rendered ytmusic-responsive-list-item-renderer rows
            var rows = document.querySelectorAll('ytmusic-responsive-list-item-renderer, ytmusic-two-row-item-renderer');
            for (var i = 0; i < rows.length && results.length < 30; i++) {
              var row = rows[i];
              var link = row.querySelector('a[href*="watch?v="]');
              if (!link) continue;
              var href = link.getAttribute('href') || '';
              var vm = href.match(/[?&]v=([A-Za-z0-9_-]{8,15})/);
              if (!vm) continue;
              var vid = vm[1];
              var titleEl = row.querySelector('.title, yt-formatted-string.title, a.yt-simple-endpoint');
              var title = (titleEl && titleEl.textContent) || link.getAttribute('title') || link.textContent || '';
              var subEl = row.querySelector('.secondary-flex-columns, .subtitle');
              var subText = (subEl && subEl.textContent) || '';
              var durMatch = subText.match(/\b(\d+:\d{2}(?::\d{2})?)\b/);
              var durTxt = durMatch ? durMatch[1] : '';
              var artist = subText
                .replace(/\b\d+:\d{2}(?::\d{2})?\b/g, '')
                .replace(/\b(Song|Video|Single|EP|Album)\b/gi, '')
                .replace(/[•·]+/g, ' · ')
                .replace(/^\s*·\s*|\s*·\s*$/g, '')
                .trim();
              var img = row.querySelector('img');
              var thumb = (img && (img.getAttribute('src') || img.getAttribute('data-src'))) || '';
              addItem(vid, title, artist, thumb, durTxt);
            }

            // 2. Fallback: walk window.ytInitialData for musicResponsiveListItemRenderer
            if (results.length < 8 && window.ytInitialData) {
              var stack = [window.ytInitialData];
              var guard = 0;
              while (stack.length > 0 && results.length < 30 && guard < 4000) {
                guard++;
                var node = stack.pop();
                if (!node || typeof node !== 'object') continue;
                if (node.musicResponsiveListItemRenderer) {
                  var r = node.musicResponsiveListItemRenderer;
                  var vid2 = (r.playlistItemData && r.playlistItemData.videoId) || '';
                  if (!vid2 && r.overlay && r.overlay.musicItemThumbnailOverlayRenderer) {
                    var ep = r.overlay.musicItemThumbnailOverlayRenderer.content &&
                             r.overlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer &&
                             r.overlay.musicItemThumbnailOverlayRenderer.content.musicPlayButtonRenderer.playNavigationEndpoint;
                    vid2 = (ep && ep.watchEndpoint && ep.watchEndpoint.videoId) || '';
                  }
                  if (vid2) {
                    var cols = r.flexColumns || [];
                    var tRuns = cols[0] && cols[0].musicResponsiveListItemFlexColumnRenderer &&
                                cols[0].musicResponsiveListItemFlexColumnRenderer.text &&
                                cols[0].musicResponsiveListItemFlexColumnRenderer.text.runs;
                    var aRuns = cols[1] && cols[1].musicResponsiveListItemFlexColumnRenderer &&
                                cols[1].musicResponsiveListItemFlexColumnRenderer.text &&
                                cols[1].musicResponsiveListItemFlexColumnRenderer.text.runs;
                    var tStr = tRuns ? tRuns.map(function(x){ return x.text || ''; }).join('') : '';
                    var aStr = aRuns ? aRuns.map(function(x){ return x.text || ''; }).join('') : '';
                    var dm = aStr.match(/\b(\d+:\d{2}(?::\d{2})?)\b/);
                    var dStr = dm ? dm[1] : '';
                    var cleanA = aStr.replace(/\b\d+:\d{2}(?::\d{2})?\b/g, '').replace(/\b(Song|Video)\b/gi, '').replace(/[•·]+/g, ' · ').replace(/^\s*·\s*|\s*·\s*$/g, '').trim();
                    var thumbs = r.thumbnail && r.thumbnail.musicThumbnailRenderer &&
                                 r.thumbnail.musicThumbnailRenderer.thumbnail &&
                                 r.thumbnail.musicThumbnailRenderer.thumbnail.thumbnails;
                    var thUrl = (thumbs && thumbs.length > 0) ? thumbs[thumbs.length - 1].url : '';
                    addItem(vid2, tStr, cleanA, thUrl, dStr);
                  }
                }
                if (Array.isArray(node)) {
                  for (var k = 0; k < node.length; k++) stack.push(node[k]);
                } else {
                  var keys = Object.keys(node);
                  for (var m = 0; m < keys.length; m++) {
                    var v = node[keys[m]];
                    if (v && typeof v === 'object') stack.push(v);
                  }
                }
              }
            }

            return JSON.stringify(results);
          } catch (e) {
            return '[]';
          }
        })();
    """.trimIndent()

    /**
     * Reads live playback progress from the shielded WebView's `<video>` element
     * and ensures playback starts cleanly when a track page loads.
     */
    fun buildPlaybackStateJs(autoPlayIfIdle: Boolean = false): String = """
        (function() {
          try {
            var v = document.querySelector('video');
            if (!v) return JSON.stringify({ hasVideo: false });
            var player = document.querySelector('.html5-video-player');
            var isAd = !!(player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')));
            if (!isAd && v.muted) v.muted = false;
            if ($autoPlayIfIdle && v.paused && !v.ended && v.readyState >= 2) {
              v.play().catch(function(){});
            }
            return JSON.stringify({
              hasVideo: true,
              paused: !!v.paused,
              ended: !!v.ended,
              currentTime: isFinite(v.currentTime) ? v.currentTime : 0,
              duration: isFinite(v.duration) ? v.duration : 0,
              buffering: v.readyState < 3
            });
          } catch (e) {
            return JSON.stringify({ hasVideo: false });
          }
        })();
    """.trimIndent()

    fun buildTogglePlayPauseJs(): String = """
        (function() {
          try {
            var v = document.querySelector('video');
            if (!v) return;
            if (v.paused) { v.muted = false; v.play().catch(function(){}); }
            else { v.pause(); }
          } catch (e) {}
        })();
    """.trimIndent()

    fun buildPauseJs(): String = """
        (function() {
          try {
            var v = document.querySelector('video');
            if (v && !v.paused) v.pause();
          } catch (e) {}
        })();
    """.trimIndent()

    /**
     * Parses the JSON string returned by `WebView.evaluateJavascript(...)`,
     * unwrapping double-quoted JS string escapes if present.
     */
    fun parseTracksJson(rawResult: String?): List<YtClientTrack> {
        if (rawResult.isNullOrBlank() || rawResult == "null") return emptyList()
        val unwrapped = unwrapJsString(rawResult)
        if (!unwrapped.startsWith("[")) return emptyList()
        return runCatching {
            val arr = JSONArray(unwrapped)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val vid = obj.optString("videoId").trim()
                    val title = obj.optString("title").trim()
                    if (vid.isEmpty() || title.isEmpty()) continue
                    val durSec = obj.optInt("durationSec", 0)
                    if (durSec in 1..59) continue
                    add(
                        YtClientTrack(
                            videoId = vid,
                            title = title,
                            artist = obj.optString("artist").ifBlank { "YouTube Music" },
                            artworkUrl = obj.optString("artworkUrl")
                                .ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
                            durationText = obj.optString("durationText"),
                            durationSec = durSec
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun parsePlaybackStateJson(rawResult: String?, currentTrack: YtClientTrack?): YtPlaybackState {
        if (rawResult.isNullOrBlank() || rawResult == "null") {
            return YtPlaybackState(currentTrack = currentTrack)
        }
        val unwrapped = unwrapJsString(rawResult)
        return runCatching {
            val obj = JSONObject(unwrapped)
            if (!obj.optBoolean("hasVideo", false)) {
                YtPlaybackState(currentTrack = currentTrack, isBuffering = currentTrack != null)
            } else {
                YtPlaybackState(
                    currentTrack = currentTrack,
                    isPlaying = !obj.optBoolean("paused", true) && !obj.optBoolean("ended", false),
                    isBuffering = obj.optBoolean("buffering", false),
                    currentSec = obj.optDouble("currentTime", 0.0),
                    durationSec = obj.optDouble("duration", 0.0)
                )
            }
        }.getOrDefault(YtPlaybackState(currentTrack = currentTrack))
    }

    fun formatSeconds(sec: Double): String {
        val total = sec.toInt().coerceAtLeast(0)
        val m = total / 60
        val s = total % 60
        return "%d:%02d".format(m, s)
    }

    private fun unwrapJsString(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.length >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
            return runCatching {
                JSONObject("{\"v\":$trimmed}").getString("v")
            }.getOrElse { trimmed.substring(1, trimmed.length - 1) }
        }
        return trimmed
    }
}
