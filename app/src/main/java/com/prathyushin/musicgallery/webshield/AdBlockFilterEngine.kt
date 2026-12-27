package com.prathyushin.musicgallery.webshield

import java.net.URI
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Result of evaluating a sub-resource or navigation URL against the multi-layer filter engine.
 */
data class FilterDecision(
    val blocked: Boolean,
    val matchedRule: String? = null,
    val category: BlockCategory = BlockCategory.NONE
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
    val isException: Boolean,
    val category: BlockCategory
)

/**
 * Layer 1: Brave Shields-style compiled network request filter engine.
 *
 * Supports EasyList / EasyPrivacy rule syntax:
 * - Domain anchors: `||doubleclick.net^` (matches domain & all subdomains in O(labels) time)
 * - Exception allowlist rules: `@@||trusted.example.com^`
 * - Third-party modifier: `$third-party` or `$3p`
 * - URL path / substring patterns: `/pagead/`, `/ads/banner`
 * - Tracking query-parameter stripping (`utm_*`, `fbclid`, `gclid`, etc.)
 */
class AdBlockFilterEngine(
    initialRules: List<String> = DEFAULT_CORE_RULES
) {
    private val blockedDomains = ConcurrentHashMap<String, BlockCategory>()
    private val blockedThirdPartyDomains = ConcurrentHashMap<String, BlockCategory>()
    private val exceptionDomains = ConcurrentHashMap.newKeySet<String>()
    private val patternRules = mutableListOf<CompiledPatternRule>()
    private val exceptionPatternRules = mutableListOf<CompiledPatternRule>()
    private val pausedPageHosts = ConcurrentHashMap.newKeySet<String>()

    init {
        loadRules(initialRules)
    }

    @Synchronized
    fun loadRules(lines: Iterable<String>) {
        for (rawLine in lines) {
            val line = rawLine.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) continue
            if (line.contains("##") || line.contains("#@#")) continue // Cosmetic rules handled by CosmeticAndScriptletShield

            val isException = line.startsWith("@@")
            val body = if (isException) line.substring(2) else line
            val parts = body.split("$", limit = 2)
            val rulePart = parts[0].trim().lowercase(Locale.ROOT)
            val options = parts.getOrNull(1)?.lowercase(Locale.ROOT).orEmpty()
            val thirdPartyOnly = options.contains("third-party") || options.split(",").any { it.trim() == "3p" }
            val category = when {
                options.contains("tracker") -> BlockCategory.TRACKER
                options.contains("popup") -> BlockCategory.POPUP_REDIRECT
                else -> BlockCategory.AD_NETWORK
            }

            if (rulePart.startsWith("||") && rulePart.endsWith("^") && !rulePart.substring(2, rulePart.length - 1).contains("/")) {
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
                        isException = isException,
                        category = category
                    )
                    if (isException) exceptionPatternRules += compiled else patternRules += compiled
                }
            }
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

        // 1. Check domain exceptions first
        if (matchesDomainSet(reqHost, exceptionDomains)) {
            return FilterDecision(false)
        }

        val lowerUrl = requestUrl.lowercase(Locale.ROOT)
        val isThirdParty = pageHost != null && !isSameSite(reqHost, pageHost)

        // 2. Check pattern exceptions
        for (ex in exceptionPatternRules) {
            if (ex.thirdPartyOnly && !isThirdParty) continue
            if (lowerUrl.contains(ex.pattern)) return FilterDecision(false)
        }

        // 3. Fast O(labels) domain suffix match against blocked hosts
        lookupDomainMap(reqHost, blockedDomains)?.let { (matchedDomain, cat) ->
            return FilterDecision(blocked = true, matchedRule = "||$matchedDomain^", category = cat)
        }

        if (isThirdParty) {
            lookupDomainMap(reqHost, blockedThirdPartyDomains)?.let { (matchedDomain, cat) ->
                return FilterDecision(blocked = true, matchedRule = "||$matchedDomain^\$third-party", category = cat)
            }
        }

        // 4. URL path/pattern rules
        for (rule in patternRules) {
            if (rule.thirdPartyOnly && !isThirdParty) continue
            if (lowerUrl.contains(rule.pattern)) {
                return FilterDecision(blocked = true, matchedRule = rule.raw, category = rule.category)
            }
        }

        return FilterDecision(false)
    }

    /**
     * Strips common cross-site tracking query parameters (`utm_*`, `fbclid`, `gclid`, etc.)
     * while preserving functional query parameters.
     */
    fun stripTrackingParams(url: String): String {
        val qIdx = url.indexOf('?')
        if (qIdx < 0) return url
        val fragIdx = url.indexOf('#', qIdx)
        val base = url.substring(0, qIdx)
        val query = if (fragIdx >= 0) url.substring(qIdx + 1, fragIdx) else url.substring(qIdx + 1)
        val fragment = if (fragIdx >= 0) url.substring(fragIdx) else ""
        if (query.isBlank()) return url

        val kept = query.split('&').filter { pair ->
            val key = pair.substringBefore('=').lowercase(Locale.ROOT)
            key.isNotEmpty() && !TRACKING_QUERY_PARAMS.contains(key) && !key.startsWith("utm_")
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
        private val TRACKING_QUERY_PARAMS = setOf(
            "fbclid", "gclid", "dclid", "msclkid", "yclid", "mc_cid", "mc_eid",
            "igshid", "si", "ref_src", "ref_url", "_hsenc", "_hsmi", "spm", "vero_id"
        )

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
         * Curated built-in EasyList / EasyPrivacy core filter rules covering major ad networks,
         * programmatic exchanges, pop-under scripts, and cross-site trackers.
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
            "||pubmatic.com^",
            "||rubiconproject.com^",
            "||openx.net^",
            "||casalemedia.com^",
            "||indexww.com^",
            "||taboola.com^",
            "||outbrain.com^",
            "||mgid.com^",
            "||revcontent.com^",
            "||media.net^",
            "||adroll.com^",
            "||smartadserver.com^",
            "||yieldmo.com^",
            "||sharethrough.com^",
            "||triplelift.com^",
            "||3lift.com^",
            "||bidswitch.net^",
            "||moatads.com^",
            "||adsafeprotected.com^",
            "||doubleverify.com^",
            "||unityads.unity3d.com^",
            "||applovin.com^",
            "||inmobi.com^",
            "||vungle.com^",
            "||ironsrc.com^",
            // Pop-under / aggressive redirect networks
            "||popads.net^\$popup",
            "||popcash.net^\$popup",
            "||propellerads.com^\$popup",
            "||exoclick.com^\$popup",
            "||juicyads.com^\$popup",
            "||adsterra.com^\$popup",
            "||hilltopads.net^\$popup",
            "||clickadu.com^\$popup",
            "||onclickmax.com^\$popup",
            // Trackers & analytics beacons (third-party)
            "||google-analytics.com^\$third-party,tracker",
            "||googletagmanager.com^\$third-party,tracker",
            "||scorecardresearch.com^\$third-party,tracker",
            "||quantserve.com^\$third-party,tracker",
            "||hotjar.com^\$third-party,tracker",
            "||fullstory.com^\$third-party,tracker",
            "||mixpanel.com^\$third-party,tracker",
            "||segment.io^\$third-party,tracker",
            "||amplitude.com^\$third-party,tracker",
            "||clarity.ms^\$third-party,tracker",
            "||connect.facebook.net^\$third-party,tracker",
            "||ads-twitter.com^\$third-party,tracker",
            "||analytics.tiktok.com^\$third-party,tracker",
            "||bat.bing.com^\$third-party,tracker",
            "||branch.io^\$third-party,tracker",
            "||appsflyer.com^\$third-party,tracker",
            "||adjust.com^\$third-party,tracker",
            // Common ad URL path patterns
            "/pagead/js/",
            "/pagead/ads",
            "/ads/banner",
            "/adserver/",
            "/ad-delivery/",
            "/prebid.js",
            "/gpt/pubads_impl",
            "googlesyndication.com/tag/js/",
            // YouTube & YouTube Music Aggressive 1st-party + 3rd-party ad/telemetry endpoints
            "||s0.2mdn.net^",
            "||static.doubleclick.net^",
            "||googleads.g.doubleclick.net^",
            "||pubads.g.doubleclick.net^",
            "||securepubads.g.doubleclick.net^",
            "||pagead2.googlesyndication.com^",
            "||tpc.googlesyndication.com^",
            "||www.youtube.com/pagead",
            "||m.youtube.com/pagead",
            "||music.youtube.com/pagead",
            "/pagead/",
            "/api/stats/ads",
            "/api/stats/atr",
            "/api/stats/qoe?",
            "/get_midroll_info",
            "/ptracking",
            "youtubei/v1/log_event",
            "youtubei/v1/ad_break"
        )
    }
}
