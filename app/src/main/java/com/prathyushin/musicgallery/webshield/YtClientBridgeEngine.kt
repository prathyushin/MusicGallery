package com.prathyushin.musicgallery.webshield

import com.prathyushin.musicgallery.explorer.api.NuclearSwitch

import com.prathyushin.musicgallery.model.Track
import com.prathyushin.musicgallery.model.TrackSource
import org.json.JSONArray
import kotlin.math.abs
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * A song/track item surfaced from the official YouTube Music web client inside
 * our Brave-Shielded sandbox so it can be rendered as a native Liquid Glass card.
 */
data class YtCatalogPage(
    val tracks: List<YtClientTrack> = emptyList(),
    val continuationToken: String? = null
)

data class YtClientTrack(
    val videoId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val durationText: String = "",
    val durationSec: Int = 0
) {
    /** Deterministic negative Track ID that never collides with MediaStore IDs. */
    fun stableTrackId(): Long = -((abs(videoId.hashCode().toLong()) and 0x3FFFFFFFL) + 9_000_000L)

    /**
     * Converts this YT Client track into a first-class MusicGallery [Track] so it flows
     * natively through Mini-Player, Now Playing, Stats, Recaps, Favorites, and Recommenders.
     */
    fun toTrack(liveDurationSec: Double = 0.0): Track {
        val effectiveDurMs = when {
            liveDurationSec > 1.0 -> (liveDurationSec * 1000.0).toLong()
            durationSec > 0 -> durationSec * 1000L
            else -> 0L
        }
        val safeArt = YtClientDomBridge.upgradeSquareArtworkUrl(artworkUrl, videoId)
        return Track(
            id = stableTrackId(),
            title = title,
            artist = artist.ifBlank { "YouTube Music" },
            album = "YouTube Music",
            durationMs = effectiveDurMs,
            artworkUri = safeArt,
            contentUri = YtClientDomBridge.buildWatchUrl(videoId),
            folderName = YT_CLIENT_FOLDER,
            source = TrackSource.OpenCatalog(providerId = "YT_CLIENT", remoteItemId = videoId),
            stableTrackKey = "youtube_music:$videoId"
        )
    }

    companion object {
        const val YT_CLIENT_FOLDER = "YT Client"
    }
}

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

            // 1. Rendered desktop & mobile YouTube Music / YouTube rows
            var rows = document.querySelectorAll(
              'ytmusic-responsive-list-item-renderer, ytmusic-two-row-item-renderer, ' +
              'ytm-music-responsive-list-item-renderer, ytm-music-two-row-item-renderer, ' +
              'ytm-compact-video-renderer, ytm-video-with-context-renderer, ytm-rich-item-renderer'
            );
            for (var i = 0; i < rows.length && results.length < 30; i++) {
              var row = rows[i];
              var link = row.querySelector('a[href*="watch?v="]');
              if (!link) continue;
              var href = link.getAttribute('href') || '';
              var vm = href.match(/[?&]v=([A-Za-z0-9_-]{8,15})/);
              if (!vm) continue;
              var vid = vm[1];
              var titleEl = row.querySelector('.title, yt-formatted-string.title, h3, h4, .media-item-headline, a.yt-simple-endpoint');
              var title = (titleEl && titleEl.textContent) || link.getAttribute('title') || link.getAttribute('aria-label') || link.textContent || '';
              var subEl = row.querySelector('.secondary-flex-columns, .subtitle, .ytm-badge-and-byline-renderer, .subhead');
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

            // 1B. Generic watch?v= links fallback on mobile pages
            if (results.length < 6) {
              var links = document.querySelectorAll('a[href*="watch?v="]');
              for (var li = 0; li < links.length && results.length < 30; li++) {
                var a = links[li];
                var lhref = a.getAttribute('href') || '';
                var lvm = lhref.match(/[?&]v=([A-Za-z0-9_-]{8,15})/);
                if (!lvm) continue;
                var lvid = lvm[1];
                var ltitle = (a.getAttribute('title') || a.getAttribute('aria-label') || a.textContent || '').replace(/\s+/g, ' ').trim();
                if (!ltitle || ltitle.length < 2 || /^(play|watch|youtube)/i.test(ltitle)) continue;
                var limg = a.querySelector('img') || (a.parentElement && a.parentElement.querySelector('img'));
                var lthumb = (limg && (limg.getAttribute('src') || limg.getAttribute('data-src'))) || '';
                addItem(lvid, ltitle, '', lthumb, '');
              }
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
     * while verifying the loaded page matches [expectedVideoId] so a previous song
     * during navigation never leaks state or gets auto-played.
     */
    fun buildPlaybackStateJs(
        autoPlayIfIdle: Boolean = false,
        expectedVideoId: String? = null
    ): String {
        val safeExpected = expectedVideoId.orEmpty().replace(Regex("[^A-Za-z0-9_-]"), "")
        return """
        (function() {
          try {
            var url = window.location.href || '';
            var vm = url.match(/[?&]v=([A-Za-z0-9_-]{6,20})/);
            var mp = document.getElementById('movie_player');
            var mpVid = (mp && typeof mp.getVideoData === 'function' && mp.getVideoData()) ? (mp.getVideoData().video_id || '') : '';
            var pageVid = mpVid || (vm ? vm[1] : '');
            var expected = '$safeExpected';
            if (expected && pageVid && pageVid !== expected) {
              return JSON.stringify({ hasVideo: false, videoId: pageVid, mismatch: true });
            }
            var v = document.querySelector('video');
            if (!v) return JSON.stringify({ hasVideo: false, videoId: pageVid });
            var player = document.querySelector('.html5-video-player');
            var isAd = !!(player && (player.classList.contains('ad-showing') || player.classList.contains('ad-interrupting')));
            if (!isAd && v.muted) v.muted = false;
            if ($autoPlayIfIdle && v.paused && !v.ended && v.readyState >= 2 && (!expected || pageVid === expected)) {
              v.play().catch(function(){});
            }
            return JSON.stringify({
              hasVideo: true,
              videoId: pageVid,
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
    }

    fun buildTogglePlayPauseJs(): String = """
        (function() {
          try {
            var v = document.querySelector('video');
            if (!v) return;
            var mp = document.getElementById('movie_player');
            if (v.paused) {
              v.muted = false;
              if (mp && typeof mp.playVideo === 'function') { mp.playVideo(); }
              v.play().catch(function(){});
            } else {
              if (mp && typeof mp.pauseVideo === 'function') { mp.pauseVideo(); }
              document.querySelectorAll('video, audio').forEach(function(m) {
                try { if (!m.paused) m.pause(); } catch (_) {}
              });
            }
          } catch (e) {}
        })();
    """.trimIndent()

    fun buildPauseJs(): String = """
        (function() {
          try {
            var mp = document.getElementById('movie_player');
            if (mp && typeof mp.pauseVideo === 'function') { mp.pauseVideo(); }
            document.querySelectorAll('video, audio').forEach(function(m) {
              try { if (!m.paused) m.pause(); } catch (_) {}
            });
          } catch (e) {}
        })();
    """.trimIndent()

    fun buildPlayJs(): String = """
        (function() {
          try {
            var v = document.querySelector('video');
            if (v && v.paused) {
              v.muted = false;
              var mp = document.getElementById('movie_player');
              if (mp && typeof mp.playVideo === 'function') { mp.playVideo(); }
              var pr = v.play();
              if (pr && pr.catch) pr.catch(function(){});
            }
          } catch (e) {}
        })();
    """.trimIndent()

    fun buildSeekToJs(seconds: Double): String {
        val safeSec = seconds.coerceAtLeast(0.0)
        return """
            (function() {
              try {
                var v = document.querySelector('video');
                if (v && isFinite($safeSec)) {
                  v.currentTime = $safeSec;
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }

    /** Extracts a YouTube video ID if [track] originated from YT Client, or null otherwise. */
    fun extractVideoId(track: Track): String? {
        if (track.stableTrackKey.startsWith("yt:")) {
            return track.stableTrackKey.removePrefix("yt:").trim().takeIf { it.length >= 8 }
        }
        if (track.stableTrackKey.startsWith("youtube_music:")) {
            return track.stableTrackKey.removePrefix("youtube_music:").trim().takeIf { it.length >= 8 }
        }
        val src = track.source
        if (src is TrackSource.OpenCatalog && src.providerId.equals("YT_CLIENT", ignoreCase = true)) {
            return src.remoteItemId.trim().takeIf { it.length >= 8 }
        }
        val uri = track.contentUri.orEmpty()
        val match = Regex("""(?:music\.)?youtube\.com/watch\?.*v=([A-Za-z0-9_-]{8,15})""").find(uri)
        return match?.groupValues?.getOrNull(1)
    }

    /** Reconstructs a [YtClientTrack] from a persisted/stats/favorites [Track]. */
    fun fromTrack(track: Track): YtClientTrack? {
        val vid = extractVideoId(track) ?: return null
        val durSec = (track.durationMs / 1000L).toInt().coerceAtLeast(0)
        return YtClientTrack(
            videoId = vid,
            title = track.title,
            artist = track.artist.ifBlank { "YouTube Music" },
            artworkUrl = track.artworkUri.orEmpty().ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
            durationText = if (durSec > 0) formatSeconds(durSec.toDouble()) else "",
            durationSec = durSec
        )
    }

    /**
     * Builds normalized taste-vector feature keys from a YT Client track so the on-device
     * recommendation engine (`RecoDao`, `VibeRecommendationEngine`, `SmartQueueDatabase`)
     * learns the user's artist, language, and time-of-day preferences from sandbox listens.
     */
    fun computeAlgorithmFeatures(track: Track, hourOfDay: Int): List<String> {
        val slot = when (hourOfDay) {
            in 5..11 -> "morning"
            in 12..16 -> "afternoon"
            in 17..21 -> "evening"
            else -> "night"
        }
        val features = mutableListOf("source:yt_client", "slot:$slot")
        val primaryArtist = track.artist
            .split(",", "&", "·", "feat.", "ft.")
            .firstOrNull()
            .orEmpty()
            .trim()
            .lowercase()
            .replace(Regex("[^a-z0-9 ]"), "")
            .trim()
        if (primaryArtist.isNotEmpty() && primaryArtist != "youtube music") {
            features += "artist:$primaryArtist"
        }
        val combined = "${track.title} ${track.artist}".lowercase()
        when {
            combined.contains("malayalam") || Regex("[\u0D00-\u0D7F]").containsMatchIn(combined) -> features += "lang:ml"
            combined.contains("hindi") || combined.contains("bollywood") || Regex("[\u0900-\u097F]").containsMatchIn(combined) -> features += "lang:hi"
            combined.contains("tamil") || Regex("[\u0B80-\u0BFF]").containsMatchIn(combined) -> features += "lang:ta"
            combined.contains("telugu") || Regex("[\u0C00-\u0C7F]").containsMatchIn(combined) -> features += "lang:te"
        }
        return features.distinct()
    }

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
            val pageVid = obj.optString("videoId").trim()
            val expectedVid = currentTrack?.videoId.orEmpty()
            if (obj.optBoolean("mismatch", false) ||
                (expectedVid.isNotEmpty() && pageVid.isNotEmpty() && pageVid != expectedVid)
            ) {
                return@runCatching YtPlaybackState(
                    currentTrack = currentTrack,
                    isPlaying = false,
                    isBuffering = currentTrack != null,
                    currentSec = 0.0,
                    durationSec = currentTrack?.durationSec?.toDouble() ?: 0.0
                )
            }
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

    fun isGenericPlaceholderTitle(title: String?): Boolean {
        val clean = title?.trim().orEmpty()
        if (clean.length < 2) return true
        return clean.equals("YouTube Music", ignoreCase = true) ||
            clean.equals("YouTube", ignoreCase = true) ||
            clean.equals("YouTube Track", ignoreCase = true) ||
            clean.equals("Home", ignoreCase = true) ||
            clean.equals("Explore", ignoreCase = true) ||
            clean.equals("Search", ignoreCase = true)
    }

    /**
     * Rich read-only metadata + playback state probe for mobile & desktop `music.youtube.com`
     * and `m.youtube.com`. Reads MediaSession, `#movie_player.getVideoData()`, player DOM, and
     * `<video>` state so the dock shows real song title & artist instead of "YouTube Music".
     */
    fun buildSandboxProbeJs(): String = """
        (function() {
          try {
            var m = document.querySelector('video, audio');
            var p = document.getElementById('movie_player');
            var ms = (navigator.mediaSession && navigator.mediaSession.metadata) ? navigator.mediaSession.metadata : null;
            var url = window.location.href || '';
            var vidMatch = url.match(/[?&]v=([A-Za-z0-9_-]{6,20})/);
            var vid = vidMatch ? vidMatch[1] : '';
            var vd = null;
            if (p && typeof p.getVideoData === 'function') {
              try { vd = p.getVideoData(); } catch (e) {}
            }
            if (!vid && vd && vd.video_id) vid = String(vd.video_id);

            function isGeneric(s) {
              var t = (s || '').replace(/\s+/g, ' ').trim();
              return !t || /^(youtube(\s+music)?|youtube\s+track|home|explore|library|search)$/i.test(t);
            }
            function pickText(selectors) {
              for (var i = 0; i < selectors.length; i++) {
                var el = document.querySelector(selectors[i]);
                if (el && el.textContent) {
                  var txt = el.textContent.replace(/\s+/g, ' ').trim();
                  if (!isGeneric(txt)) return txt;
                }
              }
              return '';
            }

            var title = '';
            if (ms && !isGeneric(ms.title)) title = ms.title.trim();
            if (!title && vd && !isGeneric(vd.title)) title = String(vd.title).trim();
            if (!title) {
              title = pickText([
                'ytmusic-player-bar .title',
                'ytmusic-player-bar yt-formatted-string.title',
                '.content-info-wrapper .title',
                'ytm-music-player-page .title',
                '.slim-video-information-title',
                'h1.title',
                'h2.slim-video-information-title',
                '.ytp-title-link'
              ]);
            }
            if (!title) {
              var docTitle = (document.title || '').replace(/\s*[-–—|]\s*YouTube(\s*Music)?$/i, '').trim();
              if (!isGeneric(docTitle)) title = docTitle;
            }

            var artist = '';
            if (ms && !isGeneric(ms.artist)) artist = ms.artist.trim();
            if (!artist && vd && !isGeneric(vd.author)) {
              artist = String(vd.author).replace(/\s*-\s*Topic$/i, '').trim();
            }
            if (!artist) {
              artist = pickText([
                'ytmusic-player-bar .byline a',
                'ytmusic-player-bar .byline',
                '.content-info-wrapper .subtitle a',
                '.content-info-wrapper .subtitle',
                '.ytm-slim-owner-renderer .slim-owner-channel-name',
                'ytm-slim-owner-renderer a'
              ]).replace(/\s*[•·].*$/, '').trim();
            }

            var art = '';
            if (ms && ms.artwork && ms.artwork.length > 0) {
              art = ms.artwork[ms.artwork.length - 1].src || '';
            }
            if (!art) {
              var imgEl = document.querySelector('ytmusic-player-bar img.image, #song-image img, .thumbnail-image-wrapper img');
              if (imgEl) art = imgEl.getAttribute('src') || '';
            }

            var playing = !!(m && !m.paused && !m.ended && m.readyState >= 2);
            var cur = (m && isFinite(m.currentTime)) ? m.currentTime : 0;
            var dur = (m && isFinite(m.duration)) ? m.duration : 0;
            if ((!dur || dur <= 0) && p && typeof p.getDuration === 'function') {
              try { var pd = p.getDuration(); if (isFinite(pd) && pd > 0) dur = pd; } catch (e) {}
            }
            return JSON.stringify({
              videoId: vid,
              title: title,
              artist: artist,
              artwork: art,
              isPlaying: playing,
              currentSec: cur,
              durationSec: dur
            });
          } catch (e) { return ''; }
        })();
    """.trimIndent()

    /**
     * Reliable play/pause toggle that directly controls the `<video>` element and `#movie_player`
     * instead of clicking arbitrary buttons whose aria-label happens to contain "Play" (e.g. "Playlist").
     */
    fun buildSandboxTogglePlayPauseJs(): String = """
        (function() {
          try {
            var m = document.querySelector('video, audio');
            var p = document.getElementById('movie_player');
            if (m) {
              if (m.paused || m.ended) {
                m.muted = false;
                if (p && typeof p.playVideo === 'function') { try { p.playVideo(); } catch (e) {} }
                var pr = m.play();
                if (pr && pr.catch) pr.catch(function(){});
                return 'playing';
              } else {
                if (p && typeof p.pauseVideo === 'function') { try { p.pauseVideo(); } catch (e) {} }
                m.pause();
                return 'paused';
              }
            }
            var btn = document.querySelector('ytmusic-player-bar #play-pause-button, ytmusic-player-bar .play-pause-button, button[aria-label="Play"], button[aria-label="Pause"]');
            if (btn) { btn.click(); return 'toggled'; }
            return 'none';
          } catch (e) { return 'none'; }
        })();
    """.trimIndent()

    /**
     * Reliable Next Track trigger for mobile & desktop YouTube Music sandbox.
     * Returns "handled" if the page player advanced, or "fallback" so Kotlin can advance via queue.
     */
    fun buildSandboxNextJs(): String = """
        (function() {
          try {
            var selectors = [
              'ytmusic-player-bar .next-button',
              'ytmusic-player-bar tp-yt-paper-icon-button.next-button',
              'button[aria-label="Next song"]',
              'button[aria-label="Next video"]',
              'button[aria-label="Next"]',
              '.ytp-next-button'
            ];
            for (var i = 0; i < selectors.length; i++) {
              var btn = document.querySelector(selectors[i]);
              if (btn && !btn.disabled && btn.getAttribute('aria-disabled') !== 'true') {
                btn.click();
                return 'handled';
              }
            }
            var p = document.getElementById('movie_player');
            if (p && typeof p.nextVideo === 'function') {
              p.nextVideo();
              return 'handled';
            }
            return 'fallback';
          } catch (e) { return 'fallback'; }
        })();
    """.trimIndent()

    /**
     * Reliable Previous Track trigger for mobile & desktop YouTube Music sandbox.
     * Returns "handled" if the page player stepped back, or "fallback" so Kotlin can step back via history/queue.
     */
    fun buildSandboxPreviousJs(): String = """
        (function() {
          try {
            var selectors = [
              'ytmusic-player-bar .previous-button',
              'ytmusic-player-bar tp-yt-paper-icon-button.previous-button',
              'button[aria-label="Previous song"]',
              'button[aria-label="Previous video"]',
              'button[aria-label="Previous"]',
              '.ytp-prev-button'
            ];
            for (var i = 0; i < selectors.length; i++) {
              var btn = document.querySelector(selectors[i]);
              if (btn && !btn.disabled && btn.getAttribute('aria-disabled') !== 'true') {
                btn.click();
                return 'handled';
              }
            }
            var p = document.getElementById('movie_player');
            if (p && typeof p.previousVideo === 'function') {
              p.previousVideo();
              return 'handled';
            }
            return 'fallback';
          } catch (e) { return 'fallback'; }
        })();
    """.trimIndent()

    fun buildSandboxSeekJs(seconds: Double): String {
        val safeSec = seconds.coerceAtLeast(0.0)
        return """
            (function() {
              try {
                var p = document.getElementById('movie_player');
                if (p && typeof p.seekTo === 'function') {
                  try { p.seekTo($safeSec, true); } catch (e) {}
                }
                var m = document.querySelector('video, audio');
                if (m && isFinite($safeSec)) {
                  m.currentTime = $safeSec;
                }
              } catch (e) {}
            })();
        """.trimIndent()
    }

    /**
     * Fast direct HTTPS catalog loader for the native YT Client Explore feed so it loads
     * immediately without getting stuck on a 1x1 hidden WebView's virtualized DOM.
     */
    suspend fun fetchCatalogViaHttp(query: String, quickFilterLabel: String): List<YtClientTrack> =
        if (NuclearSwitch.isArmed()) emptyList()
        else fetchCatalogPage(query = query, quickFilterLabel = quickFilterLabel).tracks

    /**
     * Unlimited multi-pass YouTube Music & YouTube search with continuation pagination.
     *
     * - Initial page runs Songs-filtered WEB_REMIX + Broad WEB_REMIX in parallel so official studio
     *   tracks, indie uploads, live/acoustic renditions, OSTs, and regional classics all appear.
     * - Falls back to public YouTube web search if combined hits are sparse (< 20).
     * - Subsequent pages follow the server continuation token, or smartly expand query facets
     *   ("live", "acoustic", "album", "remix", "unplugged") if continuation runs dry.
     */
    suspend fun fetchCatalogPage(
        query: String,
        quickFilterLabel: String,
        continuationToken: String? = null,
        pageIndex: Int = 1
    ): YtCatalogPage = withContext(Dispatchers.IO) {
        if (NuclearSwitch.isArmed()) return@withContext YtCatalogPage(emptyList(), null)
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

        // Continuation page (Load More / Infinite Scroll)
        if (!continuationToken.isNullOrBlank()) {
            val contPage = postInnertubeSearch(
                query = effectiveQuery,
                params = null,
                continuationToken = continuationToken
            )
            if (contPage.tracks.isNotEmpty()) {
                return@withContext contPage
            }
        }

        // Smart facet expansion when loading page 2+ without a server continuation token
        if (pageIndex > 1) {
            val suffixes = listOf(
                "official audio",
                "full song",
                "live unplugged",
                "album hits",
                "jukebox songs",
                "remix acoustic"
            )
            val suffix = suffixes[(pageIndex - 2) % suffixes.size]
            val expandedQuery = "$effectiveQuery $suffix"
            val page = coroutineScope {
                val musicJob = async { postInnertubeSearch(query = expandedQuery, params = null) }
                val webJob = async { fetchYoutubeWebSearchFallback(expandedQuery) }
                val mRes = musicJob.await()
                val wRes = webJob.await()
                val merged = LinkedHashMap<String, YtClientTrack>()
                mRes.tracks.forEach { merged[it.videoId] = it }
                wRes.forEach { merged.putIfAbsent(it.videoId, it) }
                YtCatalogPage(
                    tracks = merged.values.take(60),
                    continuationToken = mRes.continuationToken
                )
            }
            return@withContext page
        }

        // Initial page: run Songs-filtered + Broad YouTube Music in parallel for maximum availability
        val (songsPage, broadPage) = coroutineScope {
            val songsJob = async {
                postInnertubeSearch(
                    query = effectiveQuery,
                    params = "EgWKAQIIAWoMEAMQBBAJEAoQBRAV" // Songs filter
                )
            }
            val broadJob = async {
                postInnertubeSearch(
                    query = effectiveQuery,
                    params = null // Broad: catches videos, OSTs, live, covers, indie, rare regional songs
                )
            }
            songsJob.await() to broadJob.await()
        }

        val merged = LinkedHashMap<String, YtClientTrack>()
        songsPage.tracks.forEach { merged[it.videoId] = it }
        broadPage.tracks.forEach { merged.putIfAbsent(it.videoId, it) }

        // Pass 3: If results are still sparse (< 20), enrich with public YouTube web search
        if (merged.size < 20) {
            val webFallback = fetchYoutubeWebSearchFallback(effectiveQuery)
            webFallback.forEach { merged.putIfAbsent(it.videoId, it) }
        }

        val nextToken = songsPage.continuationToken ?: broadPage.continuationToken
        YtCatalogPage(
            tracks = merged.values.take(80),
            continuationToken = nextToken
        )
    }

    /**
     * Unlimited multi-pass YouTube Podcast discovery & search with continuation pagination.
     * Supports category browsing (Trending, Malayalam, India, Tech, Comedy, Stories, etc.)
     * and arbitrary free-text podcast/host/topic searches with endless Load More pages.
     */
    suspend fun fetchPodcastPage(
        query: String,
        categoryLabel: String,
        continuationToken: String? = null,
        pageIndex: Int = 1
    ): YtCatalogPage = withContext(Dispatchers.IO) {
        if (NuclearSwitch.isArmed()) return@withContext YtCatalogPage(emptyList(), null)
        val clean = query.trim()
        val effectiveQuery = if (clean.isNotEmpty()) {
            if (clean.contains("podcast", ignoreCase = true) || clean.contains("episode", ignoreCase = true)) {
                clean
            } else {
                "$clean podcast"
            }
        } else {
            when (categoryLabel.trim().lowercase()) {
                "trending", "" -> "top trending full podcast episode"
                "malayalam" -> "Malayalam full podcast interview episode"
                "india" -> "Indian full podcast episode"
                "music" -> "music artist producer podcast interview"
                "tech" -> "technology AI full podcast episode"
                "comedy" -> "comedy full podcast episode"
                "science" -> "science full podcast episode"
                "news" -> "world news daily podcast episode"
                "business" -> "business startup full podcast episode"
                "stories" -> "storytelling thriller full podcast episode"
                else -> "${categoryLabel.trim()} full podcast episode"
            }
        }

        // Continuation page (Load More / Infinite Scroll)
        if (!continuationToken.isNullOrBlank()) {
            val contPage = postInnertubeSearch(
                query = effectiveQuery,
                params = null,
                continuationToken = continuationToken
            )
            if (contPage.tracks.isNotEmpty()) {
                return@withContext contPage
            }
        }

        // Smart facet expansion for page 2+ when continuation token is exhausted
        if (pageIndex > 1) {
            val suffixes = listOf(
                "full episode",
                "interview",
                "conversation",
                "latest episode",
                "discussion",
                "show"
            )
            val suffix = suffixes[(pageIndex - 2) % suffixes.size]
            val expandedQuery = "$effectiveQuery $suffix"
            val (musicRes, webRes) = coroutineScope {
                val mJob = async { postInnertubeSearch(query = expandedQuery, params = null) }
                val wJob = async { fetchYoutubeWebSearchFallback(expandedQuery) }
                mJob.await() to wJob.await()
            }
            val merged = LinkedHashMap<String, YtClientTrack>()
            musicRes.tracks.filter { it.durationSec == 0 || it.durationSec >= 120 }
                .forEach { merged[it.videoId] = it }
            webRes.filter { it.durationSec == 0 || it.durationSec >= 120 }
                .forEach { merged.putIfAbsent(it.videoId, it) }
            return@withContext YtCatalogPage(
                tracks = merged.values.take(60),
                continuationToken = musicRes.continuationToken
            )
        }

        // Initial page: run Creator-Aware YouTube Music + YouTube Web Search in parallel
        // When searching a specific person/host, also query their exact name so channels & interviews aren't missed.
        val (musicPage, webHits, exactPersonHits) = coroutineScope {
            val mJob = async { postInnertubeSearch(query = effectiveQuery, params = null) }
            val wJob = async { fetchYoutubeWebSearchFallback(effectiveQuery) }
            val pJob = async {
                if (clean.isNotEmpty() && !clean.equals(effectiveQuery, ignoreCase = true)) {
                    fetchYoutubeWebSearchFallback("$clean interview full episode")
                } else {
                    emptyList()
                }
            }
            Triple(mJob.await(), wJob.await(), pJob.await())
        }
        val merged = LinkedHashMap<String, YtClientTrack>()
        musicPage.tracks.filter { it.durationSec == 0 || it.durationSec >= 180 }
            .forEach { merged[it.videoId] = it }
        webHits.filter { it.durationSec == 0 || it.durationSec >= 180 }
            .forEach { merged.putIfAbsent(it.videoId, it) }
        exactPersonHits.filter { it.durationSec == 0 || it.durationSec >= 180 }
            .forEach { merged.putIfAbsent(it.videoId, it) }

        val ranked = if (clean.isNotEmpty()) {
            val qLow = clean.lowercase()
            val qTokens = qLow.split(Regex("\\s+")).filter { it.length >= 2 }
            merged.values.sortedByDescending { ep ->
                val artistLow = ep.artist.lowercase()
                val titleLow = ep.title.lowercase()
                var score = 0
                if (artistLow == qLow) score += 140
                if (artistLow.contains(qLow)) score += 90
                if (titleLow.contains(qLow)) score += 60
                score += qTokens.count { artistLow.contains(it) } * 22
                score += qTokens.count { titleLow.contains(it) } * 12
                // Prefer full-length podcast episodes (>= 10 min) over short clips
                if (ep.durationSec >= 600) score += 35 else if (ep.durationSec in 1..299) score -= 20
                score
            }
        } else {
            merged.values.toList()
        }

        YtCatalogPage(
            tracks = ranked.take(80),
            continuationToken = musicPage.continuationToken
        )
    }

    /**
     * Fetches full podcast episodes for a specific YouTube creator/channel profile.
     */
    suspend fun fetchCreatorPodcastEpisodes(creatorName: String): List<YtClientTrack> =
        withContext(Dispatchers.IO) {
            if (NuclearSwitch.isArmed()) return@withContext emptyList()
            val clean = creatorName.trim()
            if (clean.isEmpty()) return@withContext emptyList()
            val (podHits, exactHits) = coroutineScope {
                val a = async { fetchYoutubeWebSearchFallback("$clean podcast full episode") }
                val b = async { postInnertubeSearch(query = "$clean podcast", params = null).tracks }
                a.await() to b.await()
            }
            val merged = LinkedHashMap<String, YtClientTrack>()
            (podHits + exactHits)
                .filter { it.durationSec == 0 || it.durationSec >= 180 }
                .forEach { merged.putIfAbsent(it.videoId, it) }
            val qLow = clean.lowercase()
            merged.values.sortedByDescending { ep ->
                val artistLow = ep.artist.lowercase()
                val titleLow = ep.title.lowercase()
                var score = 0
                if (artistLow == qLow) score += 150
                if (artistLow.contains(qLow)) score += 100
                if (titleLow.contains(qLow)) score += 40
                if (ep.durationSec >= 600) score += 30
                score
            }.take(40)
        }

    /**
     * Fetches live autocomplete search suggestions for instant song/artist discovery.
     */
    suspend fun fetchSearchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        if (NuclearSwitch.isArmed()) return@withContext emptyList()
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()

        // 1. YouTube Music autocomplete endpoint
        val fromMusic = runCatching {
            val url = URL("https://music.youtube.com/youtubei/v1/music/get_search_suggestions?prettyPrint=false")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 4_000
                readTimeout = 4_000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                setRequestProperty("Origin", "https://music.youtube.com")
                setRequestProperty("Referer", "https://music.youtube.com/")
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
            }
            val payload = JSONObject().apply {
                put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject().apply {
                            put("clientName", "WEB_REMIX")
                            put("clientVersion", "1.20250101.01.00")
                            put("hl", "en")
                            put("gl", "IN")
                        }
                    )
                )
                put("input", clean)
            }.toString()
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
            conn.disconnect()
            parseMusicSuggestionsJson(body)
        }.getOrDefault(emptyList())

        if (fromMusic.isNotEmpty()) return@withContext fromMusic

        // 2. Fallback: public YouTube suggestqueries endpoint
        runCatching {
            val enc = URLEncoder.encode(clean, "UTF-8")
            val url = URL("https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q=$enc")
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4_000
                readTimeout = 4_000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
            }
            val code = conn.responseCode
            val body = if (code in 200..299) conn.inputStream.bufferedReader().use { it.readText() } else ""
            conn.disconnect()
            val arr = JSONArray(body)
            val items = arr.optJSONArray(1) ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until items.length().coerceAtMost(8)) {
                    val s = items.optString(i).trim()
                    if (s.isNotBlank() && !s.equals(clean, ignoreCase = true)) add(s)
                }
            }
        }.getOrDefault(emptyList())
    }

    internal fun parseMusicSuggestionsJson(rawJson: String): List<String> {
        if (rawJson.isBlank()) return emptyList()
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val out = LinkedHashSet<String>()
        val stack = ArrayDeque<Any>()
        stack.add(root)
        var guard = 0
        while (stack.isNotEmpty() && out.size < 8 && guard < 3_000) {
            guard++
            when (val node = stack.removeLast()) {
                is JSONObject -> {
                    val sugg = node.optJSONObject("searchSuggestionRenderer")
                    if (sugg != null) {
                        val navQuery = sugg.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("searchEndpoint")
                            ?.optString("query").orEmpty().trim()
                        if (navQuery.isNotBlank()) out.add(navQuery)
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val v = node.opt(keys.next())
                        if (v is JSONObject || v is JSONArray) stack.add(v)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        val v = node.opt(i)
                        if (v is JSONObject || v is JSONArray) stack.add(v)
                    }
                }
            }
        }
        return out.toList()
    }

    private fun postInnertubeSearch(
        query: String,
        params: String?,
        continuationToken: String? = null
    ): YtCatalogPage = runCatching {
        val endpoint = if (!continuationToken.isNullOrBlank()) {
            val encTok = URLEncoder.encode(continuationToken, "UTF-8")
            "https://music.youtube.com/youtubei/v1/search?ctoken=$encTok&continuation=$encTok&prettyPrint=false"
        } else {
            "https://music.youtube.com/youtubei/v1/search?prettyPrint=false"
        }
        val url = URL(endpoint)
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 8_000
            readTimeout = 8_000
            doOutput = true
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            setRequestProperty("Origin", "https://music.youtube.com")
            setRequestProperty("Referer", "https://music.youtube.com/")
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
        }
        val payload = JSONObject().apply {
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject().apply {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", "1.20250101.01.00")
                        put("hl", "en")
                        put("gl", "IN")
                    }
                )
            )
            if (!continuationToken.isNullOrBlank()) {
                put("continuation", continuationToken)
            } else {
                put("query", query)
                if (!params.isNullOrBlank()) {
                    put("params", params)
                }
            }
        }.toString()
        conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val body = if (code in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else ""
        conn.disconnect()
        if (body.isNotBlank()) parseInnertubeSearchPage(body) else YtCatalogPage()
    }.getOrDefault(YtCatalogPage())

    private fun fetchYoutubeWebSearchFallback(effectiveQuery: String): List<YtClientTrack> = runCatching {
        val enc = URLEncoder.encode("$effectiveQuery song audio", "UTF-8")
        val url = URL("https://www.youtube.com/results?search_query=$enc")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 8_000
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            )
            setRequestProperty("Accept-Language", "en-US,en;q=0.9")
        }
        val code = conn.responseCode
        val html = if (code in 200..299) {
            conn.inputStream.bufferedReader().use { it.readText() }
        } else ""
        conn.disconnect()
        if (html.isBlank()) return@runCatching emptyList()
        val jsonStart = html.indexOf("var ytInitialData = ")
        if (jsonStart < 0) return@runCatching emptyList()
        val bodyStart = jsonStart + "var ytInitialData = ".length
        val endIdx = html.indexOf(";</script>", bodyStart)
        if (endIdx <= bodyStart) return@runCatching emptyList()
        parseInnertubeSearchPage(html.substring(bodyStart, endIdx)).tracks
    }.getOrDefault(emptyList())

    internal fun parseInnertubeSearchJson(rawJson: String): List<YtClientTrack> =
        parseInnertubeSearchPage(rawJson).tracks

    internal fun parseInnertubeSearchPage(rawJson: String, maxResults: Int = 80): YtCatalogPage {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return YtCatalogPage()
        val results = ArrayList<YtClientTrack>()
        val seen = HashSet<String>()
        var continuationToken: String? = null

        fun parseDurSec(txt: String): Int {
            val m = Regex("""(\d+):(\d{2})(?::(\d{2}))?""").find(txt) ?: return 0
            val g3 = m.groupValues[3]
            return if (g3.isNotEmpty()) {
                m.groupValues[1].toInt() * 3600 + m.groupValues[2].toInt() * 60 + g3.toInt()
            } else {
                m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
            }
        }

        fun runsText(obj: JSONObject?): String {
            if (obj == null) return ""
            val simple = obj.optString("simpleText").trim()
            if (simple.isNotEmpty()) return simple
            val runs = obj.optJSONArray("runs") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until runs.length()) {
                sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
            return sb.toString().trim()
        }

        fun addCandidate(vid: String, title: String, artist: String, thumb: String, durTxt: String) {
            val cleanVid = vid.trim()
            val cleanTitle = title.replace(Regex("""\s+"""), " ").trim()
            if (cleanVid.length < 8 || !seen.add(cleanVid) || isGenericPlaceholderTitle(cleanTitle)) return
            val sec = parseDurSec(durTxt)
            if (sec in 1..45) return
            val cleanArtist = artist
                .replace(Regex("""\b\d+:\d{2}(?::\d{2})?\b"""), "")
                .replace(Regex("""\b(Song|Video|Single|EP|Album)\b""", RegexOption.IGNORE_CASE), "")
                .replace(Regex("[•·]+"), " · ")
                .replace(Regex("""^\s*·\s*|\s*·\s*$"""), "")
                .trim()
                .ifBlank { "YouTube Music" }
            val art = upgradeSquareArtworkUrl(thumb, cleanVid)
            results += YtClientTrack(
                videoId = cleanVid,
                title = cleanTitle,
                artist = cleanArtist,
                artworkUrl = art,
                durationText = durTxt.trim(),
                durationSec = sec
            )
        }

        val stack = ArrayDeque<Any>()
        stack.add(root)
        var guard = 0
        while (stack.isNotEmpty() && results.size < maxResults && guard < 24_000) {
            guard++
            when (val node = stack.removeLast()) {
                is JSONObject -> {
                    if (continuationToken == null) {
                        val nextCont = node.optJSONObject("nextContinuationData")?.optString("continuation").orEmpty().trim()
                        if (nextCont.isNotBlank()) {
                            continuationToken = nextCont
                        } else {
                            val cmdTok = node.optJSONObject("continuationCommand")?.optString("token").orEmpty().trim()
                            if (cmdTok.isNotBlank()) continuationToken = cmdTok
                        }
                    }

                    val mItem = node.optJSONObject("musicResponsiveListItemRenderer")
                    if (mItem != null) {
                        var vid = mItem.optJSONObject("playlistItemData")?.optString("videoId").orEmpty()
                        if (vid.isBlank()) {
                            vid = mItem.optJSONObject("overlay")
                                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                                ?.optJSONObject("content")
                                ?.optJSONObject("musicPlayButtonRenderer")
                                ?.optJSONObject("playNavigationEndpoint")
                                ?.optJSONObject("watchEndpoint")
                                ?.optString("videoId").orEmpty()
                        }
                        if (vid.isNotBlank()) {
                            val cols = mItem.optJSONArray("flexColumns")
                            val tStr = runsText(
                                cols?.optJSONObject(0)
                                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                    ?.optJSONObject("text")
                            )
                            val aStr = runsText(
                                cols?.optJSONObject(1)
                                    ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
                                    ?.optJSONObject("text")
                            )
                            val durMatch = Regex("""\b(\d+:\d{2}(?::\d{2})?)\b""").find(aStr)
                            val thumbs = mItem.optJSONObject("thumbnail")
                                ?.optJSONObject("musicThumbnailRenderer")
                                ?.optJSONObject("thumbnail")
                                ?.optJSONArray("thumbnails")
                            val thUrl = if (thumbs != null && thumbs.length() > 0) {
                                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                            } else ""
                            addCandidate(vid, tStr, aStr, thUrl, durMatch?.groupValues?.getOrNull(1).orEmpty())
                        }
                    }

                    val twoRow = node.optJSONObject("musicTwoRowItemRenderer")
                    if (twoRow != null) {
                        val vid = twoRow.optJSONObject("navigationEndpoint")
                            ?.optJSONObject("watchEndpoint")
                            ?.optString("videoId").orEmpty()
                        if (vid.isNotBlank()) {
                            val tStr = runsText(twoRow.optJSONObject("title"))
                            val aStr = runsText(twoRow.optJSONObject("subtitle"))
                            val thumbs = twoRow.optJSONObject("thumbnailRenderer")
                                ?.optJSONObject("musicThumbnailRenderer")
                                ?.optJSONObject("thumbnail")
                                ?.optJSONArray("thumbnails")
                            val thUrl = if (thumbs != null && thumbs.length() > 0) {
                                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                            } else ""
                            addCandidate(vid, tStr, aStr, thUrl, "")
                        }
                    }

                    val vItem = node.optJSONObject("videoRenderer")
                    if (vItem != null) {
                        val vid = vItem.optString("videoId")
                        if (vid.isNotBlank()) {
                            val tStr = runsText(vItem.optJSONObject("title"))
                            val aStr = runsText(vItem.optJSONObject("ownerText"))
                                .ifBlank { runsText(vItem.optJSONObject("longBylineText")) }
                                .removeSuffix(" - Topic")
                            val dStr = runsText(vItem.optJSONObject("lengthText"))
                            val thumbs = vItem.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                            val thUrl = if (thumbs != null && thumbs.length() > 0) {
                                thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                            } else ""
                            addCandidate(vid, tStr, aStr, thUrl, dStr)
                        }
                    }

                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val v = node.opt(keys.next())
                        if (v is JSONObject || v is JSONArray) stack.add(v)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        val v = node.opt(i)
                        if (v is JSONObject || v is JSONArray) stack.add(v)
                    }
                }
            }
        }
        return YtCatalogPage(tracks = results, continuationToken = continuationToken)
    }

    /**
     * Upgrades YouTube Music square thumbnail URLs (`lh3.googleusercontent.com` / `yt3.ggpht.com`)
     * to crisp 544x544 square artwork for full-screen Now Playing, falling back to `hqdefault.jpg`.
     */
    fun upgradeSquareArtworkUrl(rawUrl: String?, videoId: String): String {
        val clean = rawUrl?.trim().orEmpty()
        val safeVid = videoId.trim().replace(Regex("""[^A-Za-z0-9_-]"""), "")
        if (clean.isBlank()) {
            return if (safeVid.isNotBlank()) "https://i.ytimg.com/vi/$safeVid/hqdefault.jpg" else ""
        }
        if (clean.contains("googleusercontent.com") || clean.contains("ggpht.com")) {
            val idx = clean.indexOf('=')
            val base = if (idx > 0) clean.substring(0, idx) else clean
            return "$base=w544-h544-l90-rj"
        }
        return clean
    }

    /**
     * Fast track-switching JS for a pre-warmed `music.youtube.com` / YouTube HTML5 player.
     * Calls `#movie_player.loadVideoById(videoId)` directly (~0.4-0.6s) without tearing down
     * the page; returns `"fallback"` if the player is not yet hydrated so Kotlin falls back to `loadUrl`.
     */
    fun buildLoadVideoByIdJs(videoId: String): String {
        val safeId = videoId.trim().replace(Regex("""[^A-Za-z0-9_-]"""), "")
        return """
            (function() {
              try {
                var p = document.getElementById('movie_player');
                if (p && typeof p.loadVideoById === 'function') {
                  p.loadVideoById('$safeId', 0);
                  var v = document.querySelector('video');
                  if (v) { v.muted = false; }
                  return 'loaded';
                }
                return 'fallback';
              } catch (e) { return 'fallback'; }
            })();
        """.trimIndent()
    }

    /**
     * Fetches 15-20 "Up Next" related radio tracks for [videoId] using YouTube Music's public
     * `WEB_REMIX` `/youtubei/v1/next` endpoint so tapping any single song populates a full queue.
     */
    suspend fun fetchNextUpTracks(videoId: String): List<YtClientTrack> =
        withContext(Dispatchers.IO) {
            if (NuclearSwitch.isArmed()) return@withContext emptyList()
            val safeId = videoId.trim().replace(Regex("""[^A-Za-z0-9_-]"""), "")
            if (safeId.length < 8) return@withContext emptyList()
            runCatching {
                val url = URL("https://music.youtube.com/youtubei/v1/next?prettyPrint=false")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 8_000
                    readTimeout = 8_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                    setRequestProperty("Origin", "https://music.youtube.com")
                    setRequestProperty("Referer", "https://music.youtube.com/")
                    setRequestProperty(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                    )
                }
                val payload = JSONObject().apply {
                    put(
                        "context",
                        JSONObject().put(
                            "client",
                            JSONObject().apply {
                                put("clientName", "WEB_REMIX")
                                put("clientVersion", "1.20250101.01.00")
                                put("hl", "en")
                                put("gl", "IN")
                            }
                        )
                    )
                    put("videoId", safeId)
                    put("playlistId", "RDAMVM$safeId")
                    put("isAudioOnly", true)
                }.toString()
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val body = if (code in 200..299) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else ""
                conn.disconnect()
                if (body.isNotBlank()) parseNextUpJson(body, excludeVideoId = safeId) else emptyList()
            }.getOrDefault(emptyList())
        }

    internal fun parseNextUpJson(rawJson: String, excludeVideoId: String = ""): List<YtClientTrack> {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return emptyList()
        val results = ArrayList<YtClientTrack>()
        val seen = HashSet<String>()
        if (excludeVideoId.isNotBlank()) seen.add(excludeVideoId.trim())

        fun parseDurSec(txt: String): Int {
            val m = Regex("""(\d+):(\d{2})(?::(\d{2}))?""").find(txt) ?: return 0
            val g3 = m.groupValues[3]
            return if (g3.isNotEmpty()) {
                m.groupValues[1].toInt() * 3600 + m.groupValues[2].toInt() * 60 + g3.toInt()
            } else {
                m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
            }
        }

        fun runsText(obj: JSONObject?): String {
            if (obj == null) return ""
            val simple = obj.optString("simpleText").trim()
            if (simple.isNotEmpty()) return simple
            val runs = obj.optJSONArray("runs") ?: return ""
            val sb = StringBuilder()
            for (i in 0 until runs.length()) {
                sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
            }
            return sb.toString().trim()
        }

        val stack = ArrayDeque<Any>()
        stack.add(root)
        var guard = 0
        while (stack.isNotEmpty() && results.size < 20 && guard < 12_000) {
            guard++
            when (val node = stack.removeLast()) {
                is JSONObject -> {
                    val panel = node.optJSONObject("playlistPanelVideoRenderer")
                    if (panel != null) {
                        val vid = panel.optString("videoId").trim()
                        if (vid.length >= 8 && seen.add(vid)) {
                            val title = runsText(panel.optJSONObject("title"))
                            if (!isGenericPlaceholderTitle(title)) {
                                val rawArtist = runsText(panel.optJSONObject("shortBylineText"))
                                    .ifBlank { runsText(panel.optJSONObject("longBylineText")) }
                                val artist = rawArtist
                                    .replace(Regex("""\s*[•·].*$"""), "")
                                    .removeSuffix(" - Topic")
                                    .trim()
                                    .ifBlank { "YouTube Music" }
                                val durTxt = runsText(panel.optJSONObject("lengthText"))
                                val durSec = parseDurSec(durTxt)
                                if (durSec == 0 || durSec >= 60) {
                                    val thumbs = panel.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
                                    val thUrl = if (thumbs != null && thumbs.length() > 0) {
                                        thumbs.optJSONObject(thumbs.length() - 1)?.optString("url").orEmpty()
                                    } else ""
                                    results += YtClientTrack(
                                        videoId = vid,
                                        title = title,
                                        artist = artist,
                                        artworkUrl = upgradeSquareArtworkUrl(thUrl, vid),
                                        durationText = durTxt,
                                        durationSec = durSec
                                    )
                                }
                            }
                        }
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val v = node.opt(keys.next())
                        if (v is JSONObject || v is JSONArray) stack.add(v)
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        val v = node.opt(i)
                        if (v is JSONObject || v is JSONArray) stack.add(v)
                    }
                }
            }
        }
        return results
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
