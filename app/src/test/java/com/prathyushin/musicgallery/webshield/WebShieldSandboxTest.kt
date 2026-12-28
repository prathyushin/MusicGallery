package com.prathyushin.musicgallery.webshield

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WebShieldSandboxTest {

    @Test
    fun networkShieldBlocksAdNetworksSubdomainsAndThirdPartyTrackers() {
        val engine = AdBlockFilterEngine()

        // Domain anchor & subdomain blocking
        assertTrue(engine.evaluate("https://googleads.g.doubleclick.net/pagead/ads", "https://news.example.com").blocked)
        assertTrue(engine.evaluate("https://pagead2.googlesyndication.com/pagead/js/adsbygoogle.js", "https://news.example.com").blocked)
        assertTrue(engine.evaluate("https://cdn.taboola.com/libtrc/impl.js", "https://news.example.com").blocked)

        // Third-party tracker blocked on third-party site
        assertTrue(engine.evaluate("https://www.google-analytics.com/g/collect", "https://blog.example.org").blocked)

        // Legitimate first-party assets stay allowed
        assertFalse(engine.evaluate("https://news.example.com/assets/app.js", "https://news.example.com").blocked)
        assertFalse(engine.evaluate("https://cdn.example.com/images/hero.webp", "https://news.example.com").blocked)
    }

    @Test
    fun exceptionRulesAndHostPauseOverrideBlocking() {
        val engine = AdBlockFilterEngine(
            listOf(
                "||ads.example.net^",
                "@@||safe.ads.example.net^"
            )
        )
        assertTrue(engine.evaluate("https://banner.ads.example.net/1.js", "https://site.org").blocked)
        assertFalse(engine.evaluate("https://safe.ads.example.net/ok.js", "https://site.org").blocked)

        engine.setShieldPausedForHost("site.org", true)
        assertFalse(engine.evaluate("https://banner.ads.example.net/1.js", "https://site.org").blocked)
    }

    @Test
    fun trackingQueryParametersAreStrippedCleanly() {
        val engine = AdBlockFilterEngine()
        val dirty = "https://example.com/article?id=42&utm_source=twitter&utm_medium=social&fbclid=abc123&page=2#top"
        assertEquals("https://example.com/article?id=42&page=2#top", engine.stripTrackingParams(dirty))
    }

    @Test
    fun navigationShieldBlocksUnsafeSchemesAndAdRedirects() {
        val engine = AdBlockFilterEngine()

        assertTrue(
            NavigationShield.evaluateNavigation("javascript:alert(1)", "https://example.com", engine, true)
                is NavigationShield.NavAction.Block
        )
        assertTrue(
            NavigationShield.evaluateNavigation("file:///etc/passwd", "https://example.com", engine, true)
                is NavigationShield.NavAction.Block
        )
        assertTrue(
            NavigationShield.evaluateNavigation("https://popads.net/go?id=9", "https://example.com", engine, true)
                is NavigationShield.NavAction.Block
        )

        val allowed = NavigationShield.evaluateNavigation(
            "https://example.com/music?track=7&utm_campaign=promo",
            "https://example.com",
            engine,
            true
        )
        assertTrue(allowed is NavigationShield.NavAction.Allow)
        assertEquals("https://example.com/music?track=7", (allowed as NavigationShield.NavAction.Allow).cleanUrl)
    }

    @Test
    fun cosmeticScriptIncludesGenericAndSiteSpecificRules() {
        CosmeticAndScriptletShield.registerSiteSelectors("demo.example.com", listOf(".promo-popup", "#sticky-ad"))
        val script = CosmeticAndScriptletShield.buildInjectionScript("demo.example.com")
        assertTrue(script.contains("ins.adsbygoogle"))
        assertTrue(script.contains(".promo-popup"))
        assertTrue(script.contains("#sticky-ad"))
        assertTrue(script.contains("MutationObserver"))
    }

    @Test
    fun sandboxedSiteStoreValidatesAndPersistsConnectedSites() {
        val ctx = RuntimeEnvironment.getApplication()
        val store = SandboxedSiteStore(ctx)

        val ok = store.addSite("My Site", "example.com")
        assertTrue(ok.isSuccess)
        val sites = store.loadSites()
        assertEquals(1, sites.size)
        assertEquals("https://example.com", sites.first().url)

        val bad = store.addSite("Local Attack", "http://127.0.0.1/admin")
        assertTrue(bad.isFailure)

        store.removeSite(sites.first().id)
        assertTrue(store.loadSites().isEmpty())
    }

    @Test
    fun ytClientShieldBlocksYouTubeAdEndpointsAndInjectsCosmeticSelectors() {
        val engine = AdBlockFilterEngine()
        assertTrue(engine.evaluate("https://m.youtube.com/api/stats/ads?adformat=1", "https://m.youtube.com").blocked)
        assertTrue(engine.evaluate("https://music.youtube.com/get_midroll_info?v=abc", "https://music.youtube.com").blocked)
        assertTrue(engine.evaluate("https://m.youtube.com/ptracking?pltype=ad", "https://m.youtube.com").blocked)
        assertFalse(engine.evaluate("https://music.youtube.com/watch?v=dQw4w9WgXcQ", "https://music.youtube.com").blocked)

        assertTrue(engine.evaluate("https://music.youtube.com/pagead/interaction/?ai=1", "https://music.youtube.com").blocked)
        assertTrue(engine.evaluate("https://www.youtube.com/api/stats/atr?ns=yt", "https://www.youtube.com").blocked)
        assertTrue(engine.evaluate("https://music.youtube.com/youtubei/v1/ad_break?key=1", "https://music.youtube.com").blocked)

        val script = CosmeticAndScriptletShield.buildInjectionScript("music.youtube.com")
        assertTrue(script.contains("ytm-promoted-sparkles-web-renderer"))
        assertTrue(script.contains("ytmusic-mealbar-promo-renderer"))

        val docStart = CosmeticAndScriptletShield.buildDocumentStartScript()
        assertTrue(docStart.contains("window !== window.top"))
        assertTrue(docStart.contains("ytInitialPlayerResponse"))
        assertTrue(docStart.contains("adPlacements"))
        assertTrue(docStart.contains("playerAds"))
        assertTrue(docStart.contains("appInstallData"))
        assertTrue(docStart.contains("removeAttribute('inert')"))
        assertTrue(docStart.contains("visibilityState"))
    }


    @Test
    fun ytClientDomBridgeParsesTracksAndFiltersShortClips() {
        val sampleJson = """[
            {"videoId":"abc12345678","title":"Veezha Veera","artist":"Sai Abhyankkar","artworkUrl":"https://i.ytimg.com/vi/abc12345678/hqdefault.jpg","durationText":"3:57","durationSec":237},
            {"videoId":"short123456","title":"Short Clip","artist":"Test","artworkUrl":"","durationText":"0:32","durationSec":32}
        ]"""
        val tracks = YtClientDomBridge.parseTracksJson(sampleJson)
        assertEquals(1, tracks.size)
        assertEquals("Veezha Veera", tracks.first().title)
        assertEquals("https://music.youtube.com/search?q=Malayalam+hit+songs", YtClientDomBridge.buildSearchUrl("", "Malayalam"))
    }

    @Test
    fun ytClientTrackMapsToUnifiedTrackAndAlgorithmFeatures() {
        val yt = YtClientTrack(
            videoId = "dQw4w9WgXcQ",
            title = "Malayalam Melody Hit",
            artist = "K. S. Chithra, Vidyasagar",
            artworkUrl = "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            durationText = "4:12",
            durationSec = 252
        )
        val track = yt.toTrack()
        assertTrue(track.id < 0L)
        assertEquals("YouTube Music", track.album)
        assertEquals("youtube_music:dQw4w9WgXcQ", track.stableTrackKey)
        assertEquals("dQw4w9WgXcQ", YtClientDomBridge.extractVideoId(track))

        val roundTrip = YtClientDomBridge.fromTrack(track)
        assertEquals("dQw4w9WgXcQ", roundTrip?.videoId)
        assertEquals("Malayalam Melody Hit", roundTrip?.title)

        val features = YtClientDomBridge.computeAlgorithmFeatures(track, hourOfDay = 20)
        assertTrue(features.contains("source:yt_client"))
        assertTrue(features.contains("slot:evening"))
        assertTrue(features.contains("lang:ml"))
        assertTrue(features.any { it.startsWith("artist:") })

        assertTrue(YtClientDomBridge.buildSeekToJs(42.5).contains("currentTime = 42.5"))
        assertTrue(YtClientDomBridge.buildPlayJs().contains("v.play()"))
    }

    @Test
    fun fourPhaseEngineSupportsImportantRedirectsAndAggressiveMode() {
        val engine = AdBlockFilterEngine(mode = ShieldMode.AGGRESSIVE)
        // Phase 1 $important rule beats @@ exception
        engine.loadRules(listOf("@@/api/stats/ads"))
        val importantDecision = engine.evaluate(
            requestUrl = "https://music.youtube.com/api/stats/ads?v=abc",
            pageUrl = "https://music.youtube.com/watch?v=abc"
        )
        assertTrue(importantDecision.blocked)
        assertEquals(RedirectResource.TRANSPARENT_GIF, importantDecision.redirectResource)

        // Phase 2 $redirect=noopjson returns NOOP_JSON placeholder
        val logEventDecision = engine.evaluate(
            requestUrl = "https://music.youtube.com/youtubei/v1/log_event?key=1",
            pageUrl = "https://music.youtube.com/watch?v=abc"
        )
        assertTrue(logEventDecision.blocked)
        assertEquals(RedirectResource.NOOP_JSON, logEventDecision.redirectResource)

        // Standard mode skips non-important first-party rules, Aggressive blocks them
        val standardEngine = AdBlockFilterEngine(mode = ShieldMode.STANDARD)
        val firstPartyStandard = standardEngine.evaluate(
            requestUrl = "https://music.youtube.com/youtubei/v1/log_event?key=1",
            pageUrl = "https://music.youtube.com/watch?v=abc"
        )
        assertFalse(firstPartyStandard.blocked)

        // Brave clean-urls.json strips si & pp while keeping v & list
        val cleaned = engine.stripTrackingParams(
            "https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RD123&si=trackme&pp=ygUIbWFsYXlhbGFt"
        )
        assertEquals("https://music.youtube.com/watch?v=dQw4w9WgXcQ&list=RD123", cleaned)
    }

    @Test
    fun documentStartScriptIncludesBraveSabrContextAndSsaiUnmuteRecovery() {
        val js = CosmeticAndScriptletShield.buildDocumentStartScript()
        assertTrue(js.contains("window !== window.top"))
        assertTrue(js.contains("YOUTUBE_PREMIUM_LOGO"))
        assertTrue(js.contains("eAFgAQ"))
        assertTrue(js.contains("appInstallData"))
        assertTrue(js.contains("pagehide"))
        assertTrue(js.contains("__mgMutedForAd"))
        assertTrue(js.contains("removeAttribute('inert')"))
    }

    @Test
    fun sandboxProbeControlsAndInnertubeParserWorkCleanly() {
        assertTrue(YtClientDomBridge.isGenericPlaceholderTitle("YouTube Music"))
        assertTrue(YtClientDomBridge.isGenericPlaceholderTitle("YouTube"))
        assertTrue(YtClientDomBridge.isGenericPlaceholderTitle("  "))
        assertFalse(YtClientDomBridge.isGenericPlaceholderTitle("FA FA FA (From \"O.M...\")"))

        val probeJs = YtClientDomBridge.buildSandboxProbeJs()
        assertTrue(probeJs.contains("getVideoData"))
        assertTrue(probeJs.contains("ytmusic-player-bar"))

        val toggleJs = YtClientDomBridge.buildSandboxTogglePlayPauseJs()
        assertTrue(toggleJs.contains("playVideo"))
        assertTrue(toggleJs.contains("pauseVideo"))
        assertFalse(toggleJs.contains("aria-label*=\"Play\""))

        val nextJs = YtClientDomBridge.buildSandboxNextJs()
        assertTrue(nextJs.contains("nextVideo"))
        assertTrue(nextJs.contains("fallback"))

        val prevJs = YtClientDomBridge.buildSandboxPreviousJs()
        assertTrue(prevJs.contains("previousVideo"))
        assertTrue(prevJs.contains("fallback"))

        val seekJs = YtClientDomBridge.buildSandboxSeekJs(19.5)
        assertTrue(seekJs.contains("seekTo(19.5, true)"))
        assertTrue(seekJs.contains("currentTime = 19.5"))

        val innertubeJson = """
            {
              "contents": {
                "items": [
                  {
                    "musicResponsiveListItemRenderer": {
                      "playlistItemData": { "videoId": "faFaFa12345" },
                      "flexColumns": [
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "FA FA FA" } ] } } },
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [ { "text": "Song • Sai Abhyankkar • 2:57" } ] } } }
                      ],
                      "thumbnail": { "musicThumbnailRenderer": { "thumbnail": { "thumbnails": [ { "url": "https://i.ytimg.com/vi/faFaFa12345/hqdefault.jpg" } ] } } }
                    }
                  },
                  {
                    "videoRenderer": {
                      "videoId": "vid98765432",
                      "title": { "runs": [ { "text": "Illuminati" } ] },
                      "ownerText": { "runs": [ { "text": "Sushin Shyam - Topic" } ] },
                      "lengthText": { "simpleText": "3:32" },
                      "thumbnail": { "thumbnails": [ { "url": "https://i.ytimg.com/vi/vid98765432/hqdefault.jpg" } ] }
                    }
                  }
                ]
              }
            }
        """.trimIndent()
        val parsed = YtClientDomBridge.parseInnertubeSearchJson(innertubeJson)
        assertEquals(2, parsed.size)
        assertTrue(parsed.any { it.videoId == "faFaFa12345" && it.title == "FA FA FA" && it.durationSec == 177 })
        assertTrue(parsed.any { it.videoId == "vid98765432" && it.title == "Illuminati" && it.artist == "Sushin Shyam" })
    }

    @Test
    fun ytClientBridgeRejectsStaleVideoIdPollsAndPausesAllMedia() {
        val nextTrack = com.prathyushin.musicgallery.webshield.YtClientTrack(
            videoId = "NEW_SONG_1234",
            title = "Next Song",
            artist = "Artist B",
            artworkUrl = "",
            durationSec = 200
        )
        val stalePoll = """{"hasVideo":true,"videoId":"OLD_SONG_9999","paused":false,"ended":false,"currentTime":95.2,"duration":210.0,"buffering":false}"""
        val parsed = com.prathyushin.musicgallery.webshield.YtClientDomBridge.parsePlaybackStateJson(stalePoll, nextTrack)
        assertFalse("Stale poll from previous videoId must not report playing", parsed.isPlaying)
        assertTrue("Stale poll should keep buffering state until new page loads", parsed.isBuffering)
        assertEquals(0.0, parsed.currentSec, 0.01)

        val pollJs = com.prathyushin.musicgallery.webshield.YtClientDomBridge.buildPlaybackStateJs(
            autoPlayIfIdle = true,
            expectedVideoId = "NEW_SONG_1234"
        )
        assertTrue(pollJs.contains("pageVid !== expected"))
        assertTrue(pollJs.contains("NEW_SONG_1234"))

        val pauseJs = com.prathyushin.musicgallery.webshield.YtClientDomBridge.buildPauseJs()
        assertTrue(pauseJs.contains("pauseVideo"))
        assertTrue(pauseJs.contains("video, audio"))
    }

    @Test
    fun unifiedStreamingWorldUpgradesArtworkBuildsLoadVideoByIdAndParsesNextUp() {
        val upgraded = YtClientDomBridge.upgradeSquareArtworkUrl(
            "https://lh3.googleusercontent.com/abc123=w60-h60-l90-rj",
            "dQw4w9WgXcQ"
        )
        assertEquals("https://lh3.googleusercontent.com/abc123=w544-h544-l90-rj", upgraded)
        assertEquals(
            "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
            YtClientDomBridge.upgradeSquareArtworkUrl("", "dQw4w9WgXcQ")
        )

        val loadJs = YtClientDomBridge.buildLoadVideoByIdJs("abc12345678")
        assertTrue(loadJs.contains("loadVideoById"))
        assertTrue(loadJs.contains("abc12345678"))
        assertTrue(loadJs.contains("fallback"))

        val nextUpJson = """
            {
              "contents": {
                "singleColumnMusicWatchNextResultsRenderer": {
                  "tabbedRenderer": {
                    "watchNextTabbedResultsRenderer": {
                      "tabs": [
                        {
                          "tabRenderer": {
                            "content": {
                              "musicQueueRenderer": {
                                "content": {
                                  "playlistPanelRenderer": {
                                    "contents": [
                                      {
                                        "playlistPanelVideoRenderer": {
                                          "videoId": "seedSong1234",
                                          "title": { "runs": [ { "text": "Current Seed" } ] },
                                          "longBylineText": { "runs": [ { "text": "Seed Artist" } ] },
                                          "lengthText": { "runs": [ { "text": "3:10" } ] },
                                          "thumbnail": { "thumbnails": [ { "url": "https://lh3.googleusercontent.com/seed=w60-h60-l90-rj" } ] }
                                        }
                                      },
                                      {
                                        "playlistPanelVideoRenderer": {
                                          "videoId": "radioSong567",
                                          "title": { "runs": [ { "text": "Aavesham Theme" } ] },
                                          "longBylineText": { "runs": [ { "text": "Sushin Shyam" }, { "text": " • " }, { "text": "Aavesham" } ] },
                                          "lengthText": { "runs": [ { "text": "3:45" } ] },
                                          "thumbnail": { "thumbnails": [ { "url": "https://lh3.googleusercontent.com/aav=w120-h120-l90-rj" } ] }
                                        }
                                      }
                                    ]
                                  }
                                }
                              }
                            }
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val radio = YtClientDomBridge.parseNextUpJson(nextUpJson, excludeVideoId = "seedSong1234")
        assertEquals(1, radio.size)
        assertEquals("radioSong567", radio.first().videoId)
        assertEquals("Aavesham Theme", radio.first().title)
        assertEquals("Sushin Shyam", radio.first().artist)
        assertEquals(225, radio.first().durationSec)
        assertTrue(radio.first().artworkUrl.endsWith("=w544-h544-l90-rj"))
    }
}
