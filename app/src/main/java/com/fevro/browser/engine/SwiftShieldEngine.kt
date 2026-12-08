package com.fevro.browser.engine

import android.net.Uri
import android.webkit.WebResourceResponse
import com.fevro.browser.data.BrowserPreferencesState
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap

data class SanitizedUrlResult(
    val cleanUrl: String,
    val strippedCount: Int
)

/**
 * SwiftShield Pro: High-performance multi-layer ad, video-ad (YouTube/VAST/VPAID/IMA),
 * tracker, popup/ad-redirect, cryptominer, and URL tracking parameter blocking engine.
 * Combines curated instant-ready offline baseline rules with live-updated Room filter lists
 * and user-defined custom rules.
 */
class SwiftShieldEngine {

    @Volatile
    private var globalEnabled: Boolean = true

    @Volatile
    private var activeBlockSet: Set<String> = emptySet()

    @Volatile
    private var allowlistedHosts: Set<String> = emptySet()

    @Volatile
    private var dynamicDomains: Set<String> = emptySet()

    // Per-site tracker exceptions: siteHost -> (trackerHost -> allowTracker: Boolean)
    @Volatile
    private var siteTrackerExceptions: Map<String, Map<String, Boolean>> = emptyMap()

    @Volatile
    private var blockAds: Boolean = true

    @Volatile
    private var blockTrackers: Boolean = false

    @Volatile
    private var blockSocial: Boolean = false

    @Volatile
    private var blockAnnoyances: Boolean = true

    @Volatile
    private var stripTrackingParams: Boolean = true

    @Volatile
    private var blockPopupsAndRedirects: Boolean = true

    @Volatile
    private var turboMode: Boolean = true

    // Bounded lock-free cache for pure third-party domain block decisions (avoids repeated suffix walks on IO threads)
    private val hostBlockCache = ConcurrentHashMap<String, Boolean>(512)

    init {
        rebuildActiveSet()
    }

    fun updatePreferences(prefs: BrowserPreferencesState) {
        globalEnabled = prefs.shieldEnabledGlobally
        blockAds = prefs.blockAds
        blockTrackers = prefs.blockTrackers
        blockSocial = prefs.blockSocial
        blockAnnoyances = prefs.blockAnnoyances
        stripTrackingParams = prefs.stripTrackingParamsEnabled
        blockPopupsAndRedirects = prefs.blockPopupsAndRedirects
        turboMode = prefs.turboModeEnabled
        rebuildActiveSet()
    }

    fun updateDynamicDomains(domains: Collection<String>) {
        dynamicDomains = domains.mapTo(HashSet(domains.size)) { it.lowercase().trim() }
        rebuildActiveSet()
    }

    fun updateAllowlist(hosts: Collection<String>) {
        allowlistedHosts = hosts.mapTo(HashSet(hosts.size)) { normalizeHost(it) }
    }

    /**
     * Configures per-site individual tracker overrides:
     * map of `siteHost -> map of (trackerHost -> allowTracker)`.
     * When `allowTracker == true`, that specific tracker domain is unblocked on `siteHost` only.
     * When `allowTracker == false`, that specific tracker domain is force-blocked on `siteHost`.
     */
    fun updateSiteTrackerExceptions(rulesBySite: Map<String, Map<String, Boolean>>) {
        val normalized = HashMap<String, Map<String, Boolean>>(rulesBySite.size)
        for ((site, trackerMap) in rulesBySite) {
            val normSite = normalizeHost(site)
            if (normSite.isBlank() || trackerMap.isEmpty()) continue
            val normTrackers = HashMap<String, Boolean>(trackerMap.size)
            for ((tracker, allow) in trackerMap) {
                val normTracker = normalizeHost(tracker)
                if (normTracker.isNotBlank()) {
                    normTrackers[normTracker] = allow
                }
            }
            if (normTrackers.isNotEmpty()) {
                normalized[normSite] = normTrackers
            }
        }
        siteTrackerExceptions = normalized
    }

    fun activeRuleCount(): Int = activeBlockSet.size

    private fun rebuildActiveSet() {
        val merged = HashSet<String>(dynamicDomains.size + 768)
        if (blockAds) {
            merged.addAll(BASELINE_AD_DOMAINS)
            merged.addAll(BASELINE_VIDEO_AD_DOMAINS)
            merged.addAll(BASELINE_POPUP_REDIRECT_DOMAINS)
        }
        if (blockTrackers) {
            merged.addAll(BASELINE_TRACKER_DOMAINS)
            merged.addAll(BASELINE_CRYPTOMINER_DOMAINS)
        }
        if (blockSocial) merged.addAll(BASELINE_SOCIAL_DOMAINS)
        if (blockAnnoyances) merged.addAll(BASELINE_ANNOYANCE_DOMAINS)
        merged.addAll(dynamicDomains)
        activeBlockSet = merged
        hostBlockCache.clear()
    }

    fun isSiteProtected(pageHost: String?): Boolean {
        if (!globalEnabled) return false
        if (pageHost.isNullOrBlank()) return true
        val norm = normalizeHost(pageHost)
        if (norm.isBlank()) return true
        return !matchesDomainSet(norm, allowlistedHosts)
    }

    /**
     * Strips known cross-site tracking query parameters (utm_*, fbclid, gclid, etc.)
     * while preserving functional parameters like search queries, video IDs, and pagination.
     */
    fun sanitizeTrackingParameters(rawUrl: String): SanitizedUrlResult {
        if (!globalEnabled || !stripTrackingParams) return SanitizedUrlResult(rawUrl, 0)
        if (!rawUrl.contains("?") || (!rawUrl.startsWith("http://", true) && !rawUrl.startsWith("https://", true))) {
            return SanitizedUrlResult(rawUrl, 0)
        }
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return SanitizedUrlResult(rawUrl, 0)
        val host = uri.host?.lowercase()?.removePrefix("www.")?.trimEnd('.')
        if (host != null && matchesDomainSet(host, allowlistedHosts)) {
            return SanitizedUrlResult(rawUrl, 0)
        }
        val names = runCatching { uri.queryParameterNames }.getOrNull() ?: return SanitizedUrlResult(rawUrl, 0)
        if (names.isEmpty()) return SanitizedUrlResult(rawUrl, 0)

        var stripped = 0
        val builder = uri.buildUpon().clearQuery()
        for (name in names) {
            val lower = name.lowercase()
            if (isTrackingParameter(lower)) {
                stripped++
            } else {
                val values = uri.getQueryParameters(name)
                if (values.isEmpty()) {
                    builder.appendQueryParameter(name, "")
                } else {
                    for (value in values) {
                        builder.appendQueryParameter(name, value)
                    }
                }
            }
        }
        return if (stripped > 0) {
            SanitizedUrlResult(builder.build().toString(), stripped)
        } else {
            SanitizedUrlResult(rawUrl, 0)
        }
    }

    /**
     * Detects known popunder, ad-redirect, and click-hijack navigation targets.
     */
    fun isPopupOrAdRedirect(targetUrl: String, currentPageHost: String?): Boolean {
        if (!globalEnabled || !blockPopupsAndRedirects) return false
        if (!isSiteProtected(currentPageHost)) return false

        val uri = runCatching { Uri.parse(targetUrl) }.getOrNull() ?: return false
        val targetHost = uri.host?.lowercase()?.removePrefix("www.") ?: return false
        val normalizedCurrent = currentPageHost?.let { normalizeHost(it) }.orEmpty()
        if (targetHost == normalizedCurrent) return false

        if (matchesDomainSet(targetHost, BASELINE_POPUP_REDIRECT_DOMAINS)) return true
        if (blockAds && matchesDomainSet(targetHost, BASELINE_AD_DOMAINS)) return true

        val lowerUrl = targetUrl.lowercase()
        if (lowerUrl.contains("/adclick") ||
            lowerUrl.contains("/aclk?") ||
            lowerUrl.contains("/clicktrack") ||
            lowerUrl.contains("/popunder") ||
            lowerUrl.contains("/pagead/aclk") ||
            lowerUrl.contains("doubleclick.net/pcs/click") ||
            lowerUrl.contains("googleadservices.com/pagead/aclk")
        ) {
            return true
        }
        return false
    }

    /**
     * Evaluates whether a sub-resource request should be blocked.
     * Runs safely on WebView IO threads with zero locking and O(domain labels) complexity.
     */
    fun shouldBlock(requestUrl: String, pageHost: String?): Boolean {
        if (!globalEnabled) return false
        val uri = runCatching { Uri.parse(requestUrl) }.getOrNull() ?: return false
        return evaluateRequest(uri, pageHost).blocked
    }

    /**
     * Fast-path overload accepting an already-parsed [Uri] from `WebResourceRequest.url`
     * to avoid redundant URI parsing and host normalization on every sub-resource request.
     */
    fun shouldBlock(uri: Uri, pageHost: String?, pageHostAlreadyNormalized: Boolean = false): Boolean {
        return evaluateRequest(uri, pageHost, pageHostAlreadyNormalized).blocked
    }

    /**
     * Full classification engine returning company attribution, tracker category, block reason,
     * and whether a per-site tracker exception allowed or force-blocked the request.
     */
    fun evaluateRequest(
        uri: Uri,
        pageHost: String?,
        pageHostAlreadyNormalized: Boolean = false
    ): TrackerBlockDecision {
        val scheme = uri.scheme
        if (scheme != null && !scheme.equals("http", true) && !scheme.equals("https", true)) {
            return CLEAN_DECISION
        }
        val reqHost = uri.host?.lowercase()?.removePrefix("www.")?.trimEnd('.') ?: return CLEAN_DECISION
        val normalizedPageHost = when {
            pageHost.isNullOrEmpty() -> ""
            pageHostAlreadyNormalized -> pageHost
            else -> normalizeHost(pageHost)
        }

        // Check per-site individual tracker exception first (allow or force-block)
        val siteRuleOverride = findSiteTrackerOverride(normalizedPageHost, reqHost)

        val siteProtected = globalEnabled &&
            (normalizedPageHost.isEmpty() || !matchesDomainSet(normalizedPageHost, allowlistedHosts))

        val path = uri.path?.lowercase().orEmpty()
        val query = uri.query?.lowercase().orEmpty()

        // Explicit per-site force-block rule applies whenever global shield is enabled
        if (siteRuleOverride == false && globalEnabled) {
            val attr = TrackerDirectory.attribute(reqHost, TrackerCategory.CUSTOM)
            return TrackerBlockDecision(
                blocked = true,
                isKnownTrackerOrAd = true,
                trackerHost = reqHost,
                company = attr.company,
                category = attr.category,
                reason = "Blocked by site rule"
            )
        }

        // Google Play Policy: do not interfere with or modify YouTube pages or streams
        if (isYouTubeHost(normalizedPageHost) || (isYouTubeHost(reqHost) && isYouTubeCoreAsset(reqHost, path))) {
            return CLEAN_DECISION
        }

        // First-party resource: allow normal assets, block pure first-party ad/tracker/video-ad endpoints
        if (reqHost == normalizedPageHost) {
            if (blockAds) {
                if (FIRST_PARTY_AD_PATH_PATTERNS.any { path.contains(it) }) {
                    return buildDecision(reqHost, TrackerCategory.ADVERTISING, "First-party ad path", siteProtected, siteRuleOverride)
                }
                if (VIDEO_AD_PATH_PATTERNS.any { path.contains(it) }) {
                    return buildDecision(reqHost, TrackerCategory.ADVERTISING, "Video ad tag", siteProtected, siteRuleOverride)
                }
            }
            if (blockTrackers && FIRST_PARTY_TRACKER_PATH_PATTERNS.any { path.contains(it) }) {
                return buildDecision(reqHost, TrackerCategory.ANALYTICS, "First-party tracker path", siteProtected, siteRuleOverride)
            }
            return CLEAN_DECISION
        }

        // Cached O(1) domain & subdomain check for third-party hosts
        val cachedHostBlock = hostBlockCache[reqHost]
        if (cachedHostBlock == true) {
            val cat = classifyBlockedHostCategory(reqHost)
            return buildDecision(reqHost, cat, "Known tracker domain", siteProtected, siteRuleOverride)
        }
        if (cachedHostBlock == null) {
            val firstLabel = reqHost.substringBefore('.')
            val hostBlocked = matchesDomainSet(reqHost, activeBlockSet) ||
                (blockAds && firstLabel in AD_SUBDOMAIN_LABELS) ||
                (blockTrackers && firstLabel in TRACKER_SUBDOMAIN_LABELS)
            if (hostBlockCache.size > 2048) {
                hostBlockCache.clear()
            }
            hostBlockCache[reqHost] = hostBlocked
            if (hostBlocked) {
                val cat = classifyBlockedHostCategory(reqHost)
                return buildDecision(reqHost, cat, "Known tracker domain", siteProtected, siteRuleOverride)
            }
        }

        // Fast skip for common static image/font/media extensions with no query params
        if (query.isEmpty() && (path.endsWith(".woff2") || path.endsWith(".woff") || path.endsWith(".ttf") ||
                path.endsWith(".webp") || path.endsWith(".avif") || path.endsWith(".png") ||
                path.endsWith(".jpg") || path.endsWith(".jpeg") || path.endsWith(".mp4") || path.endsWith(".m3u8"))
        ) {
            return CLEAN_DECISION
        }

        // URL path & script heuristics for third-party ad, VAST/VPAID video-ad, and tracker resources
        if (blockAds) {
            if (THIRD_PARTY_AD_PATH_PATTERNS.any { path.contains(it) } ||
                VIDEO_AD_PATH_PATTERNS.any { path.contains(it) }
            ) {
                return buildDecision(reqHost, TrackerCategory.ADVERTISING, "Ad script heuristic", siteProtected, siteRuleOverride)
            }
            if (query.contains("ad_type=") ||
                query.contains("adunit=") ||
                query.contains("adformat=") ||
                query.contains("vast_url=")
            ) {
                return buildDecision(reqHost, TrackerCategory.ADVERTISING, "Ad query tag", siteProtected, siteRuleOverride)
            }
        }
        if (blockTrackers) {
            if (THIRD_PARTY_TRACKER_PATH_PATTERNS.any { path.contains(it) }) {
                return buildDecision(reqHost, TrackerCategory.ANALYTICS, "Tracking script / pixel", siteProtected, siteRuleOverride)
            }
            if ((path == "/tr" || path.startsWith("/tr/")) &&
                (reqHost == "facebook.com" || query.contains("id=") || query.contains("ev="))
            ) {
                return buildDecision(reqHost, TrackerCategory.SOCIAL, "Meta tracking pixel", siteProtected, siteRuleOverride)
            }
            if ((path.endsWith("/collect") || path.contains("/g/collect") || path.contains("/j/collect") ||
                    path.contains("/r/collect") || path.contains("/mp/collect")) &&
                (query.contains("v=") || query.contains("tid=") || query.contains("cid=") || query.contains("en="))
            ) {
                return buildDecision(reqHost, TrackerCategory.ANALYTICS, "Analytics telemetry beacon", siteProtected, siteRuleOverride)
            }
            if ((query.contains("utm_source=") && path.contains("/collect")) ||
                (query.contains("fbclid=") && path.contains("pixel"))
            ) {
                return buildDecision(reqHost, TrackerCategory.ANALYTICS, "Attribution pixel", siteProtected, siteRuleOverride)
            }
        }
        return CLEAN_DECISION
    }

    private fun findSiteTrackerOverride(normalizedPageHost: String, reqHost: String): Boolean? {
        if (normalizedPageHost.isBlank()) return null
        val overrides = siteTrackerExceptions[normalizedPageHost] ?: return null
        overrides[reqHost]?.let { return it }
        var dot = reqHost.indexOf('.')
        while (dot != -1 && dot + 1 < reqHost.length) {
            val suffix = reqHost.substring(dot + 1)
            overrides[suffix]?.let { return it }
            dot = reqHost.indexOf('.', dot + 1)
        }
        return null
    }

    private fun classifyBlockedHostCategory(reqHost: String): TrackerCategory {
        return when {
            matchesDomainSet(reqHost, BASELINE_CRYPTOMINER_DOMAINS) -> TrackerCategory.CRYPTOMINER
            matchesDomainSet(reqHost, BASELINE_SOCIAL_DOMAINS) -> TrackerCategory.SOCIAL
            matchesDomainSet(reqHost, BASELINE_ANNOYANCE_DOMAINS) ||
                matchesDomainSet(reqHost, BASELINE_POPUP_REDIRECT_DOMAINS) -> TrackerCategory.ANNOYANCE
            matchesDomainSet(reqHost, BASELINE_TRACKER_DOMAINS) ||
                reqHost.substringBefore('.') in TRACKER_SUBDOMAIN_LABELS -> TrackerCategory.ANALYTICS
            matchesDomainSet(reqHost, BASELINE_AD_DOMAINS) ||
                matchesDomainSet(reqHost, BASELINE_VIDEO_AD_DOMAINS) ||
                reqHost.substringBefore('.') in AD_SUBDOMAIN_LABELS -> TrackerCategory.ADVERTISING
            matchesDomainSet(reqHost, dynamicDomains) -> TrackerCategory.CUSTOM
            else -> TrackerCategory.ANALYTICS
        }
    }

    private fun buildDecision(
        reqHost: String,
        fallbackCategory: TrackerCategory,
        reason: String,
        siteProtected: Boolean,
        siteRuleOverride: Boolean?
    ): TrackerBlockDecision {
        val attr = TrackerDirectory.attribute(reqHost, fallbackCategory)
        val allowedByRule = siteRuleOverride == true
        val shouldActuallyBlock = siteProtected && !allowedByRule
        return TrackerBlockDecision(
            blocked = shouldActuallyBlock,
            isKnownTrackerOrAd = true,
            trackerHost = reqHost,
            company = attr.company,
            category = attr.category,
            reason = if (allowedByRule) "Allowed on this site" else reason,
            allowedBySiteRule = allowedByRule
        )
    }

    private fun isExactOrSubdomain(host: String, rootDomain: String): Boolean {
        return host == rootDomain || host.endsWith(".$rootDomain")
    }

    private fun isYouTubeCoreAsset(reqHost: String, path: String): Boolean {
        if (isExactOrSubdomain(reqHost, "ytimg.com") ||
            isExactOrSubdomain(reqHost, "ggpht.com") ||
            isExactOrSubdomain(reqHost, "googlevideo.com")
        ) {
            return true
        }
        if (isExactOrSubdomain(reqHost, "youtube.com") && (
                path.startsWith("/youtubei/v1/player") ||
                    path.startsWith("/youtubei/v1/next") ||
                    path.startsWith("/youtubei/v1/browse") ||
                    path.startsWith("/youtubei/v1/search") ||
                    path.startsWith("/youtubei/v1/reel") ||
                    path.startsWith("/s/player/") ||
                    path.startsWith("/s/desktop/") ||
                    path.startsWith("/s/mobile/") ||
                    path.startsWith("/api/stats/watchtime") ||
                    path.startsWith("/api/stats/playback")
                )
        ) {
            return true
        }
        return false
    }

    /**
     * Fast-path stub response accepting an already-parsed [Uri] (avoids redundant Uri.parse + allocations).
     */
    fun emptyBlockedResponse(uri: Uri): WebResourceResponse {
        val lowerPath = uri.path?.lowercase().orEmpty()
        val hasVastHint = lowerPath.contains("/gampad/ads") ||
            (uri.query?.contains("vast", ignoreCase = true) == true)
        return buildBlockedResponse(lowerPath, hasVastHint)
    }

    /**
     * Returns a clean, resource-appropriate stub response so blocked scripts, VAST video-ad XML,
     * JSON ad APIs, stylesheets, and tracking pixels never cause JS exceptions or player hangs.
     */
    fun emptyBlockedResponse(requestUrl: String = ""): WebResourceResponse {
        val lowerUrl = requestUrl.lowercase()
        val lowerPath = runCatching { Uri.parse(requestUrl).path?.lowercase().orEmpty() }.getOrDefault("")
        val hasVastHint = lowerPath.contains("/gampad/ads") || lowerUrl.contains("vast")
        return buildBlockedResponse(lowerPath, hasVastHint)
    }

    fun emptyForbiddenResponse(): WebResourceResponse {
        return WebResourceResponse(
            "text/plain",
            "utf-8",
            403,
            "Forbidden",
            FORBIDDEN_RESPONSE_HEADERS,
            ByteArrayInputStream(EMPTY_BYTES)
        )
    }

    private fun buildBlockedResponse(lowerPath: String, hasVastHint: Boolean): WebResourceResponse {
        return when {
            lowerPath.endsWith(".xml") || hasVastHint -> WebResourceResponse(
                "application/xml",
                "utf-8",
                200,
                "OK",
                BLOCKED_RESPONSE_HEADERS,
                ByteArrayInputStream(VAST_EMPTY_BYTES)
            )
            lowerPath.endsWith(".json") || lowerPath.contains("/youtubei/v1/") || lowerPath.contains("/api/") -> WebResourceResponse(
                "application/json",
                "utf-8",
                200,
                "OK",
                BLOCKED_RESPONSE_HEADERS,
                ByteArrayInputStream(JSON_EMPTY_BYTES)
            )
            lowerPath.endsWith(".js") || lowerPath.endsWith(".mjs") -> WebResourceResponse(
                "application/javascript",
                "utf-8",
                200,
                "OK",
                BLOCKED_RESPONSE_HEADERS,
                ByteArrayInputStream(JS_EMPTY_BYTES)
            )
            lowerPath.endsWith(".css") -> WebResourceResponse(
                "text/css",
                "utf-8",
                200,
                "OK",
                BLOCKED_RESPONSE_HEADERS,
                ByteArrayInputStream(EMPTY_BYTES)
            )
            lowerPath.endsWith(".gif") || lowerPath.endsWith(".png") || lowerPath.endsWith(".jpg") ||
                lowerPath.endsWith(".jpeg") || lowerPath.endsWith(".webp") -> WebResourceResponse(
                "image/gif",
                null,
                200,
                "OK",
                BLOCKED_RESPONSE_HEADERS,
                ByteArrayInputStream(TRANSPARENT_1X1_GIF)
            )
            else -> WebResourceResponse(
                "text/plain",
                "utf-8",
                204,
                "No Content",
                BLOCKED_RESPONSE_HEADERS,
                ByteArrayInputStream(EMPTY_BYTES)
            )
        }
    }

    private fun matchesDomainSet(host: String, set: Set<String>): Boolean {
        if (set.contains(host)) return true
        var dotIndex = host.indexOf('.')
        while (dotIndex != -1 && dotIndex + 1 < host.length) {
            val suffix = host.substring(dotIndex + 1)
            if (set.contains(suffix)) return true
            dotIndex = host.indexOf('.', dotIndex + 1)
        }
        return false
    }

    private fun isTrackingParameter(lowerName: String): Boolean {
        if (lowerName in TRACKING_QUERY_PARAMS) return true
        return TRACKING_PARAM_PREFIXES.any { lowerName.startsWith(it) }
    }

    companion object {
        private val CLEAN_DECISION = TrackerBlockDecision(
            blocked = false,
            isKnownTrackerOrAd = false,
            trackerHost = "",
            company = "",
            category = TrackerCategory.ANALYTICS,
            reason = ""
        )
        private val BLOCKED_RESPONSE_HEADERS = mapOf(
            "X-Fevro-Shield" to "Blocked",
            "Access-Control-Allow-Origin" to "*"
        )
        private val FORBIDDEN_RESPONSE_HEADERS = mapOf(
            "X-Fevro-Security" to "Blocked"
        )
        private val VAST_EMPTY_BYTES = "<VAST version=\"3.0\"></VAST>".toByteArray()
        private val JSON_EMPTY_BYTES = "{}".toByteArray()
        private val JS_EMPTY_BYTES = "/* Fevro Shield */".toByteArray()
        private val EMPTY_BYTES = ByteArray(0)

        // Transparent 1x1 GIF for cleanly neutering tracking pixels & ad banners
        private val TRANSPARENT_1X1_GIF = byteArrayOf(
            0x47, 0x49, 0x46, 0x38, 0x39, 0x61, 0x01, 0x00, 0x01, 0x00,
            0x80.toByte(), 0x00, 0x00, 0x00, 0x00, 0x00, 0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte(),
            0x21, 0xF9.toByte(), 0x04, 0x01, 0x00, 0x00, 0x00, 0x00,
            0x2C, 0x00, 0x00, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0x00,
            0x02, 0x02, 0x44, 0x01, 0x00, 0x3B
        )

        private val TRACKING_PARAM_PREFIXES = listOf(
            "utm_", "mtm_", "pk_", "hsa_", "oly_", "vero_", "wicked", "mc_"
        )

        private val TRACKING_QUERY_PARAMS = setOf(
            "fbclid", "gclid", "dclid", "gbraid", "wbraid", "msclkid", "yclid",
            "twclid", "ttclid", "li_fat_id", "igshid", "igsh", "si",
            "ref_src", "ref_url", "spm", "_hsenc", "_hsmi", "mkt_tok",
            "rb_clickid", "s_cid", "scid", "irclickid", "srsltid",
            "_ga", "_gl", "_ke", "icid", "ncid", "ocid", "zanpid",
            "trk", "trkcampaign", "tracking_id", "clickid", "ad_id", "campaign_id"
        )

        private val AD_SUBDOMAIN_LABELS = setOf(
            "ads", "ad", "adserver", "adservice", "adsystem", "adtech", "adclick",
            "pagead", "popads", "pubads", "securepubads", "googleads", "adx", "adsrv"
        )

        private val TRACKER_SUBDOMAIN_LABELS = setOf(
            "metrics", "smetrics", "omtr", "telemetry", "beacon", "pixel", "track",
            "tracker", "tracking", "analytics", "matomo", "piwik", "clickstream", "collector", "rum"
        )

        private val VIDEO_AD_PATH_PATTERNS = listOf(
            "/gampad/ads", "/gampad/live/ads", "/vast.xml", "/vast/", "/vpaid",
            "/ima3.js", "/ima3_debug.js", "/ads/vast", "/adtag", "/preroll",
            "/midroll", "/adbreak", "/ad/g/"
        )

        private val FIRST_PARTY_AD_PATH_PATTERNS = listOf(
            "/pagead/", "/adsense/", "/doubleclick/", "/adserver/", "/adsbygoogle",
            "/pubads_impl", "/gpt.js", "/prebid", "/ads/banner", "/sponsored-ads"
        )

        private val FIRST_PARTY_TRACKER_PATH_PATTERNS = listOf(
            "/analytics/collect", "/telemetry/v", "/pixel.gif", "/pixel.png", "/beacon.js",
            "/beacon.min.js", "/track/event", "/g/collect", "/j/collect", "/r/collect",
            "/mp/collect", "/matomo.php", "/piwik.php", "/_vercel/insights", "/cdn-cgi/rum",
            "/cdn-cgi/zaraz/"
        )

        private val THIRD_PARTY_AD_PATH_PATTERNS = listOf(
            "/pagead/", "/adsense/", "/doubleclick/", "/adserver/", "/adsbygoogle",
            "/pubads_impl", "/gpt.js", "/prebid", "/ads.js", "/ad_banner", "/sponsor_ad",
            "/amp-ad", "/amp-auto-ads", "/amp-sticky-ad", "/show_ads.js", "/ad_status.js"
        )

        private val THIRD_PARTY_TRACKER_PATH_PATTERNS = listOf(
            "/gtag/js", "/gtm.js", "/fbevents.js", "/analytics.js", "/ga.js", "/pixel.gif",
            "/pixel.png", "/beacon.js", "/beacon.min.js", "/matomo.js", "/piwik.js",
            "/matomo.php", "/piwik.php", "/g/collect", "/j/collect", "/r/collect",
            "/mp/collect", "/_vercel/insights", "/cdn-cgi/rum", "/cdn-cgi/zaraz/", "/i/adsct"
        )

        fun isYouTubeHost(hostOrUrl: String?): Boolean {
            if (hostOrUrl.isNullOrBlank()) return false
            val norm = normalizeHost(hostOrUrl)
            return norm == "youtube.com" ||
                norm.endsWith(".youtube.com") ||
                norm == "youtu.be" ||
                norm.endsWith(".youtu.be") ||
                norm == "youtube-nocookie.com" ||
                norm.endsWith(".youtube-nocookie.com")
        }

        fun normalizeHost(hostOrUrl: String): String {
            val trimmed = hostOrUrl.trim().lowercase()
            if (trimmed.isEmpty()) return ""
            val parsedHost = if (trimmed.contains("://")) {
                runCatching { Uri.parse(trimmed).host }.getOrNull()
            } else {
                trimmed
                    .substringBefore("/")
                    .substringBefore("?")
                    .substringBefore("#")
                    .substringBefore(":")
            }
            return (parsedHost ?: trimmed).removePrefix("www.").trim().trimEnd('.')
        }

        private val VALID_DOMAIN_REGEX = Regex("^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?)+$")

        fun isValidDomain(hostOrUrl: String): Boolean {
            val normalized = normalizeHost(hostOrUrl)
            if (normalized.length > 253) return false
            return VALID_DOMAIN_REGEX.matches(normalized)
        }

        /**
         * Parses standard hosts files (`0.0.0.0 domain.com`, `127.0.0.1 domain.com`),
         * AdBlock/EasyList domain rules (`||domain.com^`), and plain domain lists.
         */
        fun parseFilterListText(rawText: String, maxRules: Int = 25000): List<String> {
            val results = LinkedHashSet<String>(minOf(maxRules, 4096))
            rawText.lineSequence().forEach { rawLine ->
                if (results.size >= maxRules) return@forEach
                val line = rawLine.trim()
                if (line.isEmpty() || line.startsWith("#") || line.startsWith("!") || line.startsWith("[")) {
                    return@forEach
                }
                val candidate = when {
                    line.startsWith("||") -> {
                        line.removePrefix("||")
                            .substringBefore("^")
                            .substringBefore("$")
                            .substringBefore("/")
                            .lowercase()
                            .removePrefix("www.")
                    }
                    line.startsWith("0.0.0.0 ") || line.startsWith("127.0.0.1 ") -> {
                        line.substringAfter(' ')
                            .trim()
                            .substringBefore(' ')
                            .substringBefore('#')
                            .lowercase()
                            .removePrefix("www.")
                    }
                    !line.contains(' ') && !line.contains('/') && line.contains('.') -> {
                        line.lowercase().removePrefix("www.")
                    }
                    else -> ""
                }
                if (isValidFilterDomain(candidate)) {
                    results.add(candidate)
                }
            }
            return results.toList()
        }

        private fun isValidFilterDomain(domain: String): Boolean {
            if (domain.length < 4 || domain.length > 180) return false
            if (domain == "localhost" || domain == "local" || domain.startsWith(".") || domain.endsWith(".")) return false
            if (!domain.contains('.')) return false
            return domain.all { it in 'a'..'z' || it in '0'..'9' || it == '.' || it == '-' }
        }

        val BASELINE_VIDEO_AD_DOMAINS = setOf(
            "imasdk.googleapis.com", "googleads.g.doubleclick.net",
            "pubads.g.doubleclick.net", "securepubads.g.doubleclick.net", "static.doubleclick.net",
            "s0.2mdn.net", "fwmrm.net", "freewheel.tv", "innovid.com", "spotxchange.com",
            "springserve.com", "vid.springserve.com", "teads.tv", "connatix.com", "primis.tech",
            "aniview.com", "stickyadstv.com", "tremorhub.com", "cedexis.com", "brightroll.com",
            "videologygroup.com", "tubemogul.com", "spotx.tv", "vidoomy.com", "brid.tv",
            "jwpltx.com", "adswizz.com", "tritondigital.com", "podscribe.com"
        )

        val BASELINE_AD_DOMAINS = setOf(
            "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com",
            "pagead2.googlesyndication.com", "tpc.googlesyndication.com", "pagead2.googleadservices.com",
            "adnxs.com", "adsrvr.org", "advertising.com", "adform.net", "adroll.com",
            "amazon-adsystem.com", "criteo.com", "criteo.net", "outbrain.com", "taboola.com",
            "pubmatic.com", "rubiconproject.com", "openx.net", "casalemedia.com", "indexww.com",
            "smartadserver.com", "sharethrough.com", "triplelift.com", "yieldmo.com", "medianet.com",
            "media.net", "mgid.com", "revcontent.com", "bidswitch.net", "contextweb.com", "lijit.com",
            "sovrn.com", "zedo.com", "adcolony.com", "applovin.com", "chartboost.com", "inmobi.com",
            "mopub.com", "unityads.unity3d.com", "vungle.com", "ironsrc.com", "tapjoy.com",
            "flurry.com", "ads.yahoo.com", "adtech.de", "ads.twitter.com", "ads.linkedin.com",
            "ads.tiktok.com", "ads.pinterest.com", "ad.doubleclick.net", "adclick.g.doubleclick.net",
            "static.ads-twitter.com", "bat.bing.com", "ads.reddit.com", "ad-delivery.net",
            "adblade.com", "adbutler.com", "adhigh.net", "adition.com", "adkernel.com",
            "admanmedia.com", "admixer.net", "adnium.com", "adocean.pl", "adrecover.com",
            "adsafeprotected.com", "adscale.de", "adsco.re", "adskeeper.co.uk", "adsymptotic.com",
            "adtarget.io", "adthrive.com", "mediavine.com", "ezoic.net", "carbonads.net",
            "carbonads.com", "buysellads.com", "buysellads.net", "ethicalads.io", "serving-sys.com",
            "2mdn.net", "moatads.com", "doubleverify.com", "integralads.com", "3lift.com",
            "33across.com", "adlightning.com", "adpushup.com", "ads-twitter.com", "adsterra.com",
            "btloader.com", "emxdgt.com", "gumgum.com", "id5-sync.com", "kargo.com", "liveintent.com",
            "magnite.com", "nativo.com", "richaudience.com", "seedtag.com", "smilewanted.com",
            "sonobi.com", "undertone.com", "unruly.co", "yieldlove.com", "zemanta.com",
            "zergnet.com", "dianomi.com", "flashtalking.com", "sizmek.com", "celtra.com",
            "bidvertiser.com", "monetag.com", "galaksion.com", "evadav.com", "richpush.co",
            "pushground.com", "zeropark.com", "popmyads.com", "adspyglass.com", "yllix.com",
            "a-ads.com", "coinzilla.com", "cointraffic.io", "bitmedia.io", "prebid.org",
            "ad-maven.com", "rtmark.net", "acint.net", "adtrue.com", "adversal.com",
            "adxpremium.services", "anyclip.com", "avantisvideo.com", "bidgear.com", "clickio.com",
            "connectad.io", "deepintent.com", "districtm.io", "eskimi.com", "ex.co",
            "freestar.com", "improvedigital.com", "iqzone.com", "justpremium.com", "lkqd.net",
            "marfeel.com", "nitropay.com", "nobid.io", "onetag-sys.com", "playwire.com",
            "raptive.com", "rkdms.com", "setupad.com", "snigelweb.com", "Sortable.com".lowercase(),
            "stpd.cloud", "tappx.com", "thetradedesk.com", "unibots.in", "venatusmedia.com",
            "vlitag.com", "yieldlab.net"
        )

        val BASELINE_POPUP_REDIRECT_DOMAINS = setOf(
            "popads.net", "popcash.net", "propellerads.com", "exoclick.com", "juicyads.com",
            "onclickads.net", "onclasrv.com", "adcash.com", "hilltopads.net", "clickadu.com",
            "admaven.com", "popunder.net", "trafficjunky.net", "trafficstars.com", "plugrush.com",
            "adsterra.network", "highcpmgate.com", "profitablegatecpm.com", "redirectvoluum.com",
            "trackvoluum.com", "pushame.com", "pushwoosh.com", "izooto.com", "subscribers.com",
            "notifpush.com", "alwingulla.com", "detikads.com", "revjet.com", "trafficforce.com",
            "ero-advertising.com", "adxpansion.com", "pushub.net", "pushwelcome.com",
            "onclickperformance.com", "onclickmax.com", "toprevenuegate.com", "effectivegatecpm.com",
            "highrevenuegate.com", "waytogrow.eu", "monetag.com", "realsrv.com", "magsrv.com"
        )

        val BASELINE_TRACKER_DOMAINS = setOf(
            "google-analytics.com", "googletagmanager.com", "analytics.google.com", "stats.g.doubleclick.net",
            "app-measurement.com", "firebaselogging-pa.googleapis.com",
            "connect.facebook.net", "pixel.facebook.com", "an.facebook.com",
            "hotjar.com", "hotjar.io", "mixpanel.com", "segment.io", "segment.com", "amplitude.com",
            "fullstory.com", "heap.io", "heapanalytics.com", "crazyegg.com", "mouseflow.com", "luckyorange.com",
            "clarity.ms", "mc.yandex.ru", "mc.yandex.com", "top-fwz1.mail.ru", "counter.yadro.ru",
            "scorecardresearch.com", "quantserve.com", "quantcount.com", "chartbeat.com", "chartbeat.net",
            "newrelic.com", "nr-data.net", "bam.nr-data.net", "omtrdc.net", "demdex.net", "adobedtm.com",
            "everesttech.net", "imrworldwide.com", "2o7.net", "bluekai.com", "krxd.net", "rlcdn.com",
            "exelator.com", "agkn.com", "tapad.com", "branch.io", "app.link", "adjust.com", "appsflyer.com",
            "kochava.com", "singular.net", "bugsnag.com", "sentry.io", "sentry-cdn.com",
            "browser-intake-datadoghq.com", "datadoghq-browser-agent.com", "logrocket.com", "lr-in.com",
            "lr-ingest.io", "kissmetrics.com", "hubspot.com", "hs-analytics.net", "hs-scripts.com",
            "hs-banner.com", "hscollectedforms.net", "marketo.net", "mktoresp.com", "pardot.com",
            "optimizely.com", "vwo.com", "visualwebsiteoptimizer.com", "ab-tasty.com", "braze.com",
            "onesignal.com", "clevertap.com", "leanplum.com", "mparticle.com", "tealiumiq.com", "tiqcdn.com",
            "ensighten.com", "parsely.com", "pixel.wp.com", "stats.wp.com", "events.redditmedia.com",
            "alb.reddit.com", "pixel.redditmedia.com", "analytics.tiktok.com", "business-api.tiktok.com",
            "mon.tiktokv.com", "tr.snapchat.com", "sc-static.net", "px.ads.linkedin.com", "snap.licdn.com",
            "ct.pinterest.com", "crwdcntrl.net", "lotame.com", "liveramp.com", "pippio.com", "mathtag.com",
            "turn.com", "eyeota.net", "narrative.io", "permutive.com", "piano.io", "tinypass.com",
            "snowplowanalytics.com", "posthog.com", "pendo.io", "intercom-clicks.com", "driftt.com",
            "qualtrics.com", "medallia.com", "contentsquare.net", "quantummetric.com", "glassboxdigital.io",
            "dynatrace.com", "c.bing.com", "bat.bing.com", "bat.r.msn.com", "analytics.twitter.com",
            "analytics.x.com", "b.scorecardresearch.com", "cdn.segment.com", "api.amplitude.com",
            "rs.fullstory.com", "cdn.mxpnl.com", "cloudflareinsights.com", "static.cloudflareinsights.com",
            "plausible.io", "usefathom.com", "umami.is", "rudderstack.com", "rudderlabs.com",
            "speedcurve.com", "rum-static.pingdom.net", "rum-collector-2.pingdom.net",
            "events.data.microsoft.com", "vortex.data.microsoft.com", "browser.events.data.msn.com",
            "dc.services.visualstudio.com", "js.monitor.azure.com", "fls-na.amazon.com", "unagi.amazon.com",
            "collector.github.com", "analytics.yahoo.com"
        )

        val BASELINE_CRYPTOMINER_DOMAINS = setOf(
            "coinhive.com", "coin-hive.com", "jsecoin.com", "cryptoloot.pro", "crypto-loot.com",
            "minero.cc", "webminepool.com", "authedmine.com", "monerominer.rocks", "ppoi.org",
            "webminerpool.com", "browsermine.com", "coinimp.com"
        )

        val BASELINE_SOCIAL_DOMAINS = setOf(
            "connect.facebook.net", "pixel.facebook.com", "platform.twitter.com", "syndication.twitter.com",
            "platform.linkedin.com", "assets.pinterest.com", "widgets.pinterest.com", "apis.google.com",
            "platform.instagram.com", "addthis.com", "sharethis.com", "addtoany.com", "disqus.com",
            "disquscdn.com", "po.st", "sumo.com", "sumome.com"
        )

        val BASELINE_ANNOYANCE_DOMAINS = setOf(
            "cookielaw.org", "onetrust.com", "cdn.cookielaw.org", "cookiebot.com", "consent.cookiebot.com",
            "trustarc.com", "consent.trustarc.com", "quantcast.mgr.consensu.org", "cmp.quantcast.com",
            "didomi.io", "sdk.privacy-center.org", "usercentrics.eu", "app.usercentrics.eu",
            "sourcepoint.mgr.consensu.org", "sp-prod.net", "privacymanager.io", "osano.com",
            "iubenda.com", "cdn.iubenda.com", "termly.io", "cookieyes.com", "optinmonster.com",
            "privy.com", "sleeknote.com", "wisepops.com", "hellobar.com", "intercom.io", "widget.intercom.io",
            "drift.com", "js.driftt.com", "tawk.to", "embed.tawk.to", "zendesk.com",
            "fundingchoicesmessages.google.com", "consentmanager.net", "ketch.com", "transcend.io"
        )
    }
}
