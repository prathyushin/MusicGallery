package com.prathyushin.musicgallery.webshield

import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Brave Shields blocking mode:
 * - [STANDARD]: blocks third-party ads/trackers and explicit domain rules while allowing first-party paths.
 * - [AGGRESSIVE]: also enforces first-party path/script rules (essential for YouTube & YouTube Music).
 */
enum class ShieldMode {
    STANDARD,
    AGGRESSIVE
}

/**
 * MIME-typed noop redirect placeholders modeled after `brave/adblock-resources`
 * so blocked ad scripts/JSON/pixels never throw syntax errors or stall playback.
 */
enum class RedirectResource {
    NONE,
    EMPTY_TEXT,
    NOOP_JS,
    NOOP_JSON,
    TRANSPARENT_GIF
}

/**
 * Result of evaluating a sub-resource or navigation URL against the 4-phase filter engine.
 */
data class FilterDecision(
    val blocked: Boolean,
    val matchedRule: String? = null,
    val category: BlockCategory = BlockCategory.NONE,
    val redirectResource: RedirectResource = RedirectResource.NONE
)

enum class BlockCategory {
    NONE,
    AD_NETWORK,
    TRACKER,
    POPUP_REDIRECT,
    CUSTOM_RULE
}

private data class CompiledPatternRule(
    val raw: String,
    val pattern: String,
    val thirdPartyOnly: Boolean,
    val firstPartyOnly: Boolean,
    val isException: Boolean,
    val isImportant: Boolean,
    val allowedDomains: Set<String>,
    val category: BlockCategory,
    val redirectResource: RedirectResource
)

/**
 * Layer 1: Brave Shields (`adblock-rust`) inspired 4-phase token-indexed network filter engine.
 *
 * Evaluation phases (matching Brave's adblock-rust architecture):
 * 1. **Important rules (`$important`)** — short-circuit immediately without consulting exceptions.
 * 2. **Redirect rules (`$redirect=noopjs|noopjson|1x1-gif`)** — checked against exceptions, returning
 *    valid MIME-typed placeholder payloads so scripts don't break or trigger anti-adblock checks.
 * 3. **Standard / Aggressive filters** — O(labels) domain map + rarest-token inverted index.
 * 4. **Exceptions (`@@`)** — negate Phase 2/3 matches.
 */
class AdBlockFilterEngine(
    initialRules: List<String> = DEFAULT_CORE_RULES,
    @Volatile var mode: ShieldMode = ShieldMode.AGGRESSIVE
) {
    private val blockedDomains = ConcurrentHashMap<String, BlockCategory>()
    private val blockedThirdPartyDomains = ConcurrentHashMap<String, BlockCategory>()
    private val exceptionDomains = ConcurrentHashMap.newKeySet<String>()

    private val importantRules = mutableListOf<CompiledPatternRule>()
    private val redirectRules = mutableListOf<CompiledPatternRule>()
    private val patternRules = mutableListOf<CompiledPatternRule>()
    private val exceptionPatternRules = mutableListOf<CompiledPatternRule>()

    // Inverted token index (rarest token -> rules) + fallback list for tokenless rules
    private val tokenIndex = HashMap<String, MutableList<CompiledPatternRule>>()
    private val fallbackPatternRules = mutableListOf<CompiledPatternRule>()

    private val pausedPageHosts = ConcurrentHashMap.newKeySet<String>()

    init {
        loadRules(initialRules)
    }

    @Synchronized
    fun loadRules(lines: Iterable<String>) {
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) continue
            if (line.contains("##") || line.contains("#@#") || line.contains("#?#")) continue

            val isException = line.startsWith("@@")
            val body = if (isException) line.substring(2) else line
            val parts = body.split("$", limit = 2)
            val rulePart = parts[0].trim().lowercase(Locale.ROOT)
            val optionsRaw = parts.getOrNull(1)?.lowercase(Locale.ROOT).orEmpty()
            val optionTokens = optionsRaw.split(",").map { it.trim() }.filter { it.isNotEmpty() }

            val thirdPartyOnly = optionTokens.any { it == "third-party" || it == "3p" }
            val firstPartyOnly = optionTokens.any { it == "first-party" || it == "1p" || it == "~third-party" }
            val isImportant = optionTokens.any { it == "important" }

            val domainOpt = optionTokens.firstOrNull { it.startsWith("domain=") }
            val allowedDomains = domainOpt
                ?.removePrefix("domain=")
                ?.split("|")
                ?.map { it.trim().trimStart('.') }
                ?.filter { it.isNotEmpty() && !it.startsWith("~") }
                ?.toSet()
                .orEmpty()

            val redirectOpt = optionTokens.firstOrNull { it.startsWith("redirect=") }
                ?.removePrefix("redirect=")
            val redirectResource = when (redirectOpt) {
                "noopjs", "noop.js" -> RedirectResource.NOOP_JS
                "noopjson", "noop.json" -> RedirectResource.NOOP_JSON
                "1x1-gif", "1x1.gif" -> RedirectResource.TRANSPARENT_GIF
                "empty", "nooptext" -> RedirectResource.EMPTY_TEXT
                else -> RedirectResource.NONE
            }

            val category = when {
                optionTokens.any { it == "tracker" } -> BlockCategory.TRACKER
                optionTokens.any { it == "popup" } -> BlockCategory.POPUP_REDIRECT
                else -> BlockCategory.AD_NETWORK
            }

            val isPureDomainRule = rulePart.startsWith("||") &&
                rulePart.endsWith("^") &&
                !rulePart.substring(2, rulePart.length - 1).contains("/") &&
                !isImportant &&
                redirectResource == RedirectResource.NONE &&
                allowedDomains.isEmpty() &&
                !firstPartyOnly

            if (isPureDomainRule) {
                val host = rulePart.substring(2, rulePart.length - 1).trimStart('.')
                if (host.isNotEmpty()) {
                    when {
                        isException -> exceptionDomains.add(host)
                        thirdPartyOnly -> blockedThirdPartyDomains[host] = category
                        else -> blockedDomains[host] = category
                    }
                }
            } else if (rulePart.isNotEmpty()) {
                val cleaned = rulePart.removePrefix("||").removeSuffix("^").replace("*", "")
                if (cleaned.length >= 3) {
                    val compiled = CompiledPatternRule(
                        raw = line,
                        pattern = cleaned,
                        thirdPartyOnly = thirdPartyOnly,
                        firstPartyOnly = firstPartyOnly,
                        isException = isException,
                        isImportant = isImportant,
                        allowedDomains = allowedDomains,
                        category = category,
                        redirectResource = redirectResource
                    )
                    when {
                        isException -> exceptionPatternRules += compiled
                        isImportant -> importantRules += compiled
                        redirectResource != RedirectResource.NONE -> redirectRules += compiled
                        else -> {
                            patternRules += compiled
                            indexPatternRule(compiled)
                        }
                    }
                }
            }
        }
    }

    private fun indexPatternRule(rule: CompiledPatternRule) {
        val tokens = extractTokens(rule.pattern).filterNot { it in COMMON_STOP_TOKENS }
        val chosen = tokens.maxByOrNull { it.length }
        if (chosen != null) {
            tokenIndex.getOrPut(chosen) { mutableListOf() }.add(rule)
        } else {
            fallbackPatternRules += rule
        }
    }

    fun setShieldPausedForHost(host: String, paused: Boolean) {
        val norm = normalizeHost(host) ?: return
        if (paused) pausedPageHosts.add(norm) else pausedPageHosts.remove(norm)
    }

    fun isShieldPausedForHost(host: String?): Boolean {
        val norm = normalizeHost(host) ?: return false
        return matchesDomainSet(norm, pausedPageHosts)
    }

    fun evaluate(requestUrl: String, pageUrl: String? = null): FilterDecision {
        val reqHost = extractHost(requestUrl) ?: return FilterDecision(false)
        val pageHost = pageUrl?.let { extractHost(it) }

        if (pageHost != null && matchesDomainSet(pageHost, pausedPageHosts)) {
            return FilterDecision(false)
        }

        val lowerUrl = requestUrl.lowercase(Locale.ROOT)
        val isThirdParty = pageHost != null && !isSameSite(reqHost, pageHost)
        val isFirstParty = pageHost != null && !isThirdParty

        // PHASE 1: Important rules (short-circuit immediately, bypassing exceptions)
        for (rule in importantRules) {
            if (matchesCompiledRule(rule, lowerUrl, pageHost, isThirdParty, isFirstParty)) {
                return FilterDecision(
                    blocked = true,
                    matchedRule = rule.raw,
                    category = rule.category,
                    redirectResource = if (rule.redirectResource != RedirectResource.NONE) {
                        rule.redirectResource
                    } else {
                        inferRedirectForUrl(lowerUrl)
                    }
                )
            }
        }

        // Helper for Phase 4 Exceptions (evaluated before accepting Phase 2 or Phase 3 blocks)
        fun isExcepted(): Boolean {
            if (matchesDomainSet(reqHost, exceptionDomains)) return true
            for (ex in exceptionPatternRules) {
                if (matchesCompiledRule(ex, lowerUrl, pageHost, isThirdParty, isFirstParty)) return true
            }
            return false
        }

        // PHASE 2: Redirect rules (noopjs, noopjson, 1x1-gif)
        for (rule in redirectRules) {
            if (matchesCompiledRule(rule, lowerUrl, pageHost, isThirdParty, isFirstParty)) {
                if (isExcepted()) return FilterDecision(false)
                return FilterDecision(
                    blocked = true,
                    matchedRule = rule.raw,
                    category = rule.category,
                    redirectResource = rule.redirectResource
                )
            }
        }

        // PHASE 3A: Fast O(labels) domain suffix match against blocked hosts
        lookupDomainMap(reqHost, blockedDomains)?.let { (matchedDomain, cat) ->
            if (isExcepted()) return FilterDecision(false)
            return FilterDecision(
                blocked = true,
                matchedRule = "||$matchedDomain^",
                category = cat,
                redirectResource = inferRedirectForUrl(lowerUrl)
            )
        }

        if (isThirdParty) {
            lookupDomainMap(reqHost, blockedThirdPartyDomains)?.let { (matchedDomain, cat) ->
                if (isExcepted()) return FilterDecision(false)
                return FilterDecision(
                    blocked = true,
                    matchedRule = "||$matchedDomain^\$third-party",
                    category = cat,
                    redirectResource = inferRedirectForUrl(lowerUrl)
                )
            }
        }

        // PHASE 3B: Token-indexed pattern rules (O(url_tokens) lookup instead of full linear scan)
        val urlTokens = extractTokens(lowerUrl)
        for (tok in urlTokens) {
            val bucket = tokenIndex[tok] ?: continue
            for (rule in bucket) {
                if (matchesCompiledRule(rule, lowerUrl, pageHost, isThirdParty, isFirstParty)) {
                    if (isExcepted()) return FilterDecision(false)
                    return FilterDecision(
                        blocked = true,
                        matchedRule = rule.raw,
                        category = rule.category,
                        redirectResource = inferRedirectForUrl(lowerUrl)
                    )
                }
            }
        }
        for (rule in fallbackPatternRules) {
            if (matchesCompiledRule(rule, lowerUrl, pageHost, isThirdParty, isFirstParty)) {
                if (isExcepted()) return FilterDecision(false)
                return FilterDecision(
                    blocked = true,
                    matchedRule = rule.raw,
                    category = rule.category,
                    redirectResource = inferRedirectForUrl(lowerUrl)
                )
            }
        }

        return FilterDecision(false)
    }

    private fun matchesCompiledRule(
        rule: CompiledPatternRule,
        lowerUrl: String,
        pageHost: String?,
        isThirdParty: Boolean,
        isFirstParty: Boolean
    ): Boolean {
        if (rule.thirdPartyOnly && !isThirdParty) return false
        if (rule.firstPartyOnly && !isFirstParty) return false
        // In STANDARD mode (non-important), allow first-party resources (Brave Shields Standard behavior)
        if (!rule.isImportant && !rule.isException && mode == ShieldMode.STANDARD && isFirstParty) {
            return false
        }
        if (rule.allowedDomains.isNotEmpty()) {
            if (pageHost == null || !matchesDomainSet(pageHost, rule.allowedDomains)) return false
        }
        return lowerUrl.contains(rule.pattern)
    }

    private fun inferRedirectForUrl(lowerUrl: String): RedirectResource {
        val path = lowerUrl.substringBefore('?')
        return when {
            path.endsWith(".js") || lowerUrl.contains("ptracking") -> RedirectResource.NOOP_JS
            path.endsWith(".json") || lowerUrl.contains("/youtubei/v1/log_event") -> RedirectResource.NOOP_JSON
            path.endsWith(".gif") || path.endsWith(".png") || lowerUrl.contains("pagead/interaction") -> RedirectResource.TRANSPARENT_GIF
            else -> RedirectResource.EMPTY_TEXT
        }
    }

    /**
     * Strips cross-site tracking query parameters (`utm_*`, `fbclid`, `gclid`, plus Brave's
     * `clean-urls.json` YouTube parameters `si`, `pp`, `feature`, `kw`) while preserving
     * functional parameters (`v`, `list`, `t`, `index`, `q`).
     */
    fun stripTrackingParams(url: String): String {
        val qIdx = url.indexOf('?')
        if (qIdx < 0) return url
        val fragIdx = url.indexOf('#', qIdx)
        val base = url.substring(0, qIdx)
        val query = if (fragIdx >= 0) url.substring(qIdx + 1, fragIdx) else url.substring(qIdx + 1)
        val fragment = if (fragIdx >= 0) url.substring(fragIdx) else ""
        if (query.isBlank()) return url

        val host = extractHost(url).orEmpty()
        val isYouTube = host == "youtube.com" || host.endsWith(".youtube.com") || host == "youtu.be"

        val kept = query.split('&').filter { pair ->
            val key = pair.substringBefore('=').lowercase(Locale.ROOT)
            if (key.isEmpty()) return@filter false
            if (TRACKING_QUERY_PARAMS.contains(key) || key.startsWith("utm_")) return@filter false
            if (isYouTube && YOUTUBE_CLEAN_URL_PARAMS.contains(key)) return@filter false
            true
        }
        return if (kept.isEmpty()) {
            base + fragment
        } else {
            "$base?${kept.joinToString("&")}$fragment"
        }
    }

    private fun lookupDomainMap(host: String, map: Map<String, BlockCategory>): Pair<String, BlockCategory>? {
        var current: String? = host
        while (current != null && current.isNotEmpty()) {
            val cat = map[current]
            if (cat != null) return current to cat
            val dot = current.indexOf('.')
            current = if (dot >= 0 && dot + 1 < current.length) current.substring(dot + 1) else null
        }
        return null
    }

    private fun matchesDomainSet(host: String, set: Set<String>): Boolean {
        var current: String? = host
        while (current != null && current.isNotEmpty()) {
            if (current in set) return true
            val dot = current.indexOf('.')
            current = if (dot >= 0 && dot + 1 < current.length) current.substring(dot + 1) else null
        }
        return false
    }

    companion object {
        val shared: AdBlockFilterEngine by lazy { AdBlockFilterEngine() }

        private val TOKEN_SPLIT_REGEX = Regex("[^a-z0-9_]+")
        private val COMMON_STOP_TOKENS = setOf("http", "https", "www", "com", "net", "org", "api", "v1", "js", "json")

        private val TRACKING_QUERY_PARAMS = setOf(
            "fbclid", "gclid", "dclid", "msclkid", "yclid", "mc_cid", "mc_eid",
            "igshid", "si", "ref_src", "ref_url", "_hsenc", "_hsmi", "spm", "vero_id"
        )

        // Brave clean-urls.json YouTube tracking params (preserves v, list, t, index, q)
        private val YOUTUBE_CLEAN_URL_PARAMS = setOf(
            "pp", "feature", "kw", "ab_channel"
        )

        internal fun extractTokens(input: String): Set<String> {
            return input.lowercase(Locale.ROOT)
                .split(TOKEN_SPLIT_REGEX)
                .filter { it.length >= 3 }
                .toSet()
        }

        fun extractHost(url: String): String? {
            return runCatching {
                normalizeHost(URI(url.trim()).host)
            }.getOrNull()
        }

        fun normalizeHost(host: String?): String? {
            val clean = host?.trim()?.lowercase(Locale.ROOT)?.trimEnd('.') ?: return null
            return clean.takeIf { it.isNotEmpty() }
        }

        fun isSameSite(hostA: String, hostB: String): Boolean {
            if (hostA == hostB) return true
            val regA = registrableDomain(hostA)
            val regB = registrableDomain(hostB)
            return regA == regB
        }

        private fun registrableDomain(host: String): String {
            val parts = host.split('.').filter { it.isNotEmpty() }
            if (parts.size <= 2) return host
            val lastTwo = "${parts[parts.size - 2]}.${parts[parts.size - 1]}"
            val commonMultiTld = setOf("co.uk", "co.in", "com.au", "co.jp", "org.uk", "net.in")
            return if (lastTwo in commonMultiTld && parts.size >= 3) {
                "${parts[parts.size - 3]}.$lastTwo"
            } else {
                lastTwo
            }
        }

        /**
         * Curated built-in EasyList / EasyPrivacy / Brave Shields / uAssets core filter rules.
         */
        val DEFAULT_CORE_RULES: List<String> = listOf(
            // Major ad networks & exchanges
            "||doubleclick.net^",
            "||googlesyndication.com^",
            "||googleadservices.com^",
            "||adservice.google.com^",
            "||adnxs.com^",
            "||adsrvr.org^",
            "||advertising.com^",
            "||amazon-adsystem.com^",
            "||criteo.com^",
            "||criteo.net^",
            "||taboola.com^",
            "||outbrain.com^",
            "||pubmatic.com^",
            "||rubiconproject.com^",
            "||openx.net^",
            "||casalemedia.com^",
            "||indexww.com^",
            "||moatads.com^",
            "||media.net^",
            "||mgid.com^",
            "||revcontent.com^",
            "||popads.net^\$popup",
            "||popcash.net^\$popup",
            "||propellerads.com^\$popup",
            "||adsterra.com^\$popup",
            "||exoclick.com^\$popup",
            "||zedo.com^",
            "||serving-sys.com^",
            "||smartadserver.com^",
            "||yieldmo.com^",
            "||sharethrough.com^",
            "||triplelift.com^",
            "||33across.com^",
            "||bidswitch.net^",
            "||spotxchange.com^",
            "||teads.tv^",
            "||unityads.unity3d.com^",
            "||applovin.com^",
            "||vungle.com^",
            "||inmobi.com^",
            "||chartboost.com^",

            // Cross-site analytics, session replay & trackers
            "||google-analytics.com^\$tracker",
            "||googletagmanager.com^\$tracker",
            "||googletagservices.com^\$tracker",
            "||connect.facebook.net^\$third-party,tracker",
            "||pixel.facebook.com^\$tracker",
            "||analytics.tiktok.com^\$tracker",
            "||ads-twitter.com^\$tracker",
            "||static.ads-twitter.com^\$tracker",
            "||bat.bing.com^\$tracker",
            "||hotjar.com^\$tracker",
            "||fullstory.com^\$tracker",
            "||mixpanel.com^\$tracker",
            "||segment.io^\$tracker",
            "||amplitude.com^\$tracker",
            "||scorecardresearch.com^\$tracker",
            "||quantserve.com^\$tracker",
            "||newrelic.com^\$tracker",
            "||nr-data.net^\$tracker",
            "||clarity.ms^\$tracker",
            "||branch.io^\$tracker",
            "||appsflyer.com^\$tracker",
            "||adjust.com^\$tracker",

            // Brave Shields / uAssets / NoYouTubeAds first-party & telemetry rules (Aggressive)
            "/pagead/adview\$important,redirect=1x1-gif",
            "/pagead/interaction/\$important,redirect=1x1-gif",
            "/pagead/ads",
            "/api/stats/ads\$important,redirect=1x1-gif",
            "/api/stats/atr\$important,redirect=1x1-gif",
            "/api/stats/qoe?adformat=\$important,redirect=empty",
            "/youtubei/v1/log_event\$redirect=noopjson,tracker",
            "/youtubei/v1/ad_break\$important,redirect=noopjson",
            "/ptracking\$redirect=noopjs,tracker",
            "/get_midroll_info\$important,redirect=noopjson",
            "/get_video_info?adformat=\$important",
            "googleads.g.doubleclick.net",
            "pagead2.googlesyndication.com",
            "static.doubleclick.net",
            "/ads/banner",
            "/adserver/",
            "/ad_beacon",
            "/doubleclick/",
            "/prebid.js\$redirect=noopjs",
            "/gpt.js\$redirect=noopjs",
            "/adsbygoogle.js\$redirect=noopjs",
            "_ad_\$3p,domain=youtube.com|music.youtube.com"
        )
    }
}
