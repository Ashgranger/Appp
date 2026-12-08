package com.fevro.browser.engine

import java.util.Locale

enum class TrackerCategory(val label: String, val shortLabel: String) {
    ANALYTICS("Analytics & Telemetry", "Analytics"),
    ADVERTISING("Advertising & Ad-Tech", "Ads"),
    SOCIAL("Social Trackers", "Social"),
    FINGERPRINTING("Session Replay & Fingerprinting", "Replay/FP"),
    CRYPTOMINER("Cryptominer", "Miner"),
    ANNOYANCE("Consent & Popups", "Annoyances"),
    CUSTOM("Custom Filter", "Custom")
}

data class TrackerAttribution(
    val company: String,
    val category: TrackerCategory,
    val riskLevel: Int = 2 // 1 = Low, 2 = Medium, 3 = High
)

data class TrackerBlockDecision(
    val blocked: Boolean,
    val isKnownTrackerOrAd: Boolean,
    val trackerHost: String,
    val company: String,
    val category: TrackerCategory,
    val reason: String,
    val allowedBySiteRule: Boolean = false
)

data class SiteTrackerRecord(
    val trackerHost: String,
    val company: String,
    val category: TrackerCategory,
    val reason: String,
    val blockedHits: Int = 0,
    val allowedHits: Int = 0,
    val lastSeenAt: Long = System.currentTimeMillis()
) {
    val totalHits: Int get() = blockedHits + allowedHits
    val isCurrentlyAllowed: Boolean get() = allowedHits > 0 && blockedHits == 0
}

data class TrackerLogEntry(
    val id: Long,
    val trackerHost: String,
    val url: String,
    val company: String,
    val category: TrackerCategory,
    val reason: String,
    val wasBlocked: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

data class SitePrivacyGrade(
    val letter: String,
    val score: Int,
    val label: String,
    val summary: String
)

/**
 * Pure on-device tracker attribution directory and Privacy Grade calculator.
 * Maps tracker/ad hostnames to parent companies, tracker categories, and risk levels
 * with zero network calls and O(domain labels) suffix lookup.
 */
object TrackerDirectory {

    private val COMPANY_OWNERSHIP: Map<String, TrackerAttribution> = mapOf(
        // Google
        "google-analytics.com" to TrackerAttribution("Google", TrackerCategory.ANALYTICS, 2),
        "googletagmanager.com" to TrackerAttribution("Google", TrackerCategory.ANALYTICS, 2),
        "analytics.google.com" to TrackerAttribution("Google", TrackerCategory.ANALYTICS, 2),
        "app-measurement.com" to TrackerAttribution("Google", TrackerCategory.ANALYTICS, 2),
        "firebaselogging-pa.googleapis.com" to TrackerAttribution("Google", TrackerCategory.ANALYTICS, 2),
        "doubleclick.net" to TrackerAttribution("Google", TrackerCategory.ADVERTISING, 3),
        "googlesyndication.com" to TrackerAttribution("Google", TrackerCategory.ADVERTISING, 2),
        "googleadservices.com" to TrackerAttribution("Google", TrackerCategory.ADVERTISING, 2),
        "adservice.google.com" to TrackerAttribution("Google", TrackerCategory.ADVERTISING, 2),
        "imasdk.googleapis.com" to TrackerAttribution("Google", TrackerCategory.ADVERTISING, 2),
        "2mdn.net" to TrackerAttribution("Google", TrackerCategory.ADVERTISING, 2),
        "fundingchoicesmessages.google.com" to TrackerAttribution("Google", TrackerCategory.ANNOYANCE, 1),
        "apis.google.com" to TrackerAttribution("Google", TrackerCategory.SOCIAL, 1),

        // Meta / Facebook
        "connect.facebook.net" to TrackerAttribution("Meta", TrackerCategory.SOCIAL, 3),
        "pixel.facebook.com" to TrackerAttribution("Meta", TrackerCategory.SOCIAL, 3),
        "an.facebook.com" to TrackerAttribution("Meta", TrackerCategory.ADVERTISING, 3),
        "facebook.com" to TrackerAttribution("Meta", TrackerCategory.SOCIAL, 3),
        "platform.instagram.com" to TrackerAttribution("Meta", TrackerCategory.SOCIAL, 2),

        // Microsoft / LinkedIn / GitHub
        "clarity.ms" to TrackerAttribution("Microsoft", TrackerCategory.FINGERPRINTING, 3),
        "bat.bing.com" to TrackerAttribution("Microsoft", TrackerCategory.ADVERTISING, 2),
        "c.bing.com" to TrackerAttribution("Microsoft", TrackerCategory.ANALYTICS, 2),
        "bat.r.msn.com" to TrackerAttribution("Microsoft", TrackerCategory.ADVERTISING, 2),
        "events.data.microsoft.com" to TrackerAttribution("Microsoft", TrackerCategory.ANALYTICS, 2),
        "vortex.data.microsoft.com" to TrackerAttribution("Microsoft", TrackerCategory.ANALYTICS, 2),
        "browser.events.data.msn.com" to TrackerAttribution("Microsoft", TrackerCategory.ANALYTICS, 2),
        "dc.services.visualstudio.com" to TrackerAttribution("Microsoft", TrackerCategory.ANALYTICS, 1),
        "js.monitor.azure.com" to TrackerAttribution("Microsoft", TrackerCategory.ANALYTICS, 1),
        "adnxs.com" to TrackerAttribution("Microsoft Xandr", TrackerCategory.ADVERTISING, 3),
        "px.ads.linkedin.com" to TrackerAttribution("LinkedIn", TrackerCategory.SOCIAL, 2),
        "snap.licdn.com" to TrackerAttribution("LinkedIn", TrackerCategory.SOCIAL, 2),
        "ads.linkedin.com" to TrackerAttribution("LinkedIn", TrackerCategory.ADVERTISING, 2),
        "platform.linkedin.com" to TrackerAttribution("LinkedIn", TrackerCategory.SOCIAL, 2),
        "collector.github.com" to TrackerAttribution("GitHub", TrackerCategory.ANALYTICS, 1),

        // Amazon
        "amazon-adsystem.com" to TrackerAttribution("Amazon", TrackerCategory.ADVERTISING, 3),
        "fls-na.amazon.com" to TrackerAttribution("Amazon", TrackerCategory.ANALYTICS, 2),
        "unagi.amazon.com" to TrackerAttribution("Amazon", TrackerCategory.ANALYTICS, 2),

        // Adobe
        "omtrdc.net" to TrackerAttribution("Adobe", TrackerCategory.ANALYTICS, 2),
        "demdex.net" to TrackerAttribution("Adobe", TrackerCategory.ADVERTISING, 3),
        "adobedtm.com" to TrackerAttribution("Adobe", TrackerCategory.ANALYTICS, 2),
        "2o7.net" to TrackerAttribution("Adobe", TrackerCategory.ANALYTICS, 2),
        "everesttech.net" to TrackerAttribution("Adobe", TrackerCategory.ADVERTISING, 2),

        // ByteDance / TikTok
        "analytics.tiktok.com" to TrackerAttribution("ByteDance", TrackerCategory.SOCIAL, 3),
        "ads.tiktok.com" to TrackerAttribution("ByteDance", TrackerCategory.ADVERTISING, 3),
        "business-api.tiktok.com" to TrackerAttribution("ByteDance", TrackerCategory.ANALYTICS, 3),
        "mon.tiktokv.com" to TrackerAttribution("ByteDance", TrackerCategory.ANALYTICS, 3),

        // X / Twitter
        "analytics.twitter.com" to TrackerAttribution("X / Twitter", TrackerCategory.SOCIAL, 2),
        "analytics.x.com" to TrackerAttribution("X / Twitter", TrackerCategory.SOCIAL, 2),
        "ads.twitter.com" to TrackerAttribution("X / Twitter", TrackerCategory.ADVERTISING, 2),
        "static.ads-twitter.com" to TrackerAttribution("X / Twitter", TrackerCategory.ADVERTISING, 2),
        "ads-twitter.com" to TrackerAttribution("X / Twitter", TrackerCategory.ADVERTISING, 2),
        "platform.twitter.com" to TrackerAttribution("X / Twitter", TrackerCategory.SOCIAL, 2),
        "syndication.twitter.com" to TrackerAttribution("X / Twitter", TrackerCategory.SOCIAL, 2),

        // Snap / Reddit / Pinterest
        "tr.snapchat.com" to TrackerAttribution("Snap", TrackerCategory.SOCIAL, 2),
        "sc-static.net" to TrackerAttribution("Snap", TrackerCategory.SOCIAL, 2),
        "events.redditmedia.com" to TrackerAttribution("Reddit", TrackerCategory.SOCIAL, 2),
        "alb.reddit.com" to TrackerAttribution("Reddit", TrackerCategory.ADVERTISING, 2),
        "pixel.redditmedia.com" to TrackerAttribution("Reddit", TrackerCategory.SOCIAL, 2),
        "ads.reddit.com" to TrackerAttribution("Reddit", TrackerCategory.ADVERTISING, 2),
        "ct.pinterest.com" to TrackerAttribution("Pinterest", TrackerCategory.SOCIAL, 2),
        "ads.pinterest.com" to TrackerAttribution("Pinterest", TrackerCategory.ADVERTISING, 2),
        "assets.pinterest.com" to TrackerAttribution("Pinterest", TrackerCategory.SOCIAL, 2),
        "widgets.pinterest.com" to TrackerAttribution("Pinterest", TrackerCategory.SOCIAL, 2),

        // Session Replay & Fingerprinting (High Risk)
        "hotjar.com" to TrackerAttribution("Hotjar", TrackerCategory.FINGERPRINTING, 3),
        "hotjar.io" to TrackerAttribution("Hotjar", TrackerCategory.FINGERPRINTING, 3),
        "fullstory.com" to TrackerAttribution("FullStory", TrackerCategory.FINGERPRINTING, 3),
        "mouseflow.com" to TrackerAttribution("Mouseflow", TrackerCategory.FINGERPRINTING, 3),
        "crazyegg.com" to TrackerAttribution("Crazy Egg", TrackerCategory.FINGERPRINTING, 3),
        "luckyorange.com" to TrackerAttribution("Lucky Orange", TrackerCategory.FINGERPRINTING, 3),
        "logrocket.com" to TrackerAttribution("LogRocket", TrackerCategory.FINGERPRINTING, 3),
        "lr-in.com" to TrackerAttribution("LogRocket", TrackerCategory.FINGERPRINTING, 3),
        "lr-ingest.io" to TrackerAttribution("LogRocket", TrackerCategory.FINGERPRINTING, 3),
        "contentsquare.net" to TrackerAttribution("Contentsquare", TrackerCategory.FINGERPRINTING, 3),
        "quantummetric.com" to TrackerAttribution("Quantum Metric", TrackerCategory.FINGERPRINTING, 3),
        "glassboxdigital.io" to TrackerAttribution("Glassbox", TrackerCategory.FINGERPRINTING, 3),
        "heap.io" to TrackerAttribution("Heap", TrackerCategory.FINGERPRINTING, 2),
        "heapanalytics.com" to TrackerAttribution("Heap", TrackerCategory.FINGERPRINTING, 2),

        // Major Ad-Tech & Data Brokers
        "criteo.com" to TrackerAttribution("Criteo", TrackerCategory.ADVERTISING, 3),
        "criteo.net" to TrackerAttribution("Criteo", TrackerCategory.ADVERTISING, 3),
        "taboola.com" to TrackerAttribution("Taboola", TrackerCategory.ADVERTISING, 3),
        "outbrain.com" to TrackerAttribution("Outbrain", TrackerCategory.ADVERTISING, 3),
        "adsrvr.org" to TrackerAttribution("The Trade Desk", TrackerCategory.ADVERTISING, 3),
        "thetradedesk.com" to TrackerAttribution("The Trade Desk", TrackerCategory.ADVERTISING, 3),
        "pubmatic.com" to TrackerAttribution("PubMatic", TrackerCategory.ADVERTISING, 2),
        "rubiconproject.com" to TrackerAttribution("Magnite", TrackerCategory.ADVERTISING, 2),
        "magnite.com" to TrackerAttribution("Magnite", TrackerCategory.ADVERTISING, 2),
        "openx.net" to TrackerAttribution("OpenX", TrackerCategory.ADVERTISING, 2),
        "casalemedia.com" to TrackerAttribution("Index Exchange", TrackerCategory.ADVERTISING, 2),
        "indexww.com" to TrackerAttribution("Index Exchange", TrackerCategory.ADVERTISING, 2),
        "adform.net" to TrackerAttribution("Adform", TrackerCategory.ADVERTISING, 2),
        "adroll.com" to TrackerAttribution("NextRoll", TrackerCategory.ADVERTISING, 2),
        "bluekai.com" to TrackerAttribution("Oracle", TrackerCategory.ADVERTISING, 3),
        "addthis.com" to TrackerAttribution("Oracle", TrackerCategory.SOCIAL, 2),
        "krxd.net" to TrackerAttribution("Salesforce", TrackerCategory.ADVERTISING, 3),
        "pardot.com" to TrackerAttribution("Salesforce", TrackerCategory.ANALYTICS, 2),
        "rlcdn.com" to TrackerAttribution("LiveRamp", TrackerCategory.ADVERTISING, 3),
        "liveramp.com" to TrackerAttribution("LiveRamp", TrackerCategory.ADVERTISING, 3),
        "pippio.com" to TrackerAttribution("LiveRamp", TrackerCategory.ADVERTISING, 3),
        "crwdcntrl.net" to TrackerAttribution("Lotame", TrackerCategory.ADVERTISING, 3),
        "lotame.com" to TrackerAttribution("Lotame", TrackerCategory.ADVERTISING, 3),
        "tapad.com" to TrackerAttribution("Tapad", TrackerCategory.ADVERTISING, 3),
        "id5-sync.com" to TrackerAttribution("ID5", TrackerCategory.ADVERTISING, 3),
        "doubleverify.com" to TrackerAttribution("DoubleVerify", TrackerCategory.ADVERTISING, 2),
        "integralads.com" to TrackerAttribution("IAS", TrackerCategory.ADVERTISING, 2),
        "adsafeprotected.com" to TrackerAttribution("IAS", TrackerCategory.ADVERTISING, 2),
        "moatads.com" to TrackerAttribution("Oracle Moat", TrackerCategory.ADVERTISING, 2),
        "media.net" to TrackerAttribution("Media.net", TrackerCategory.ADVERTISING, 2),
        "mgid.com" to TrackerAttribution("MGID", TrackerCategory.ADVERTISING, 2),
        "revcontent.com" to TrackerAttribution("Revcontent", TrackerCategory.ADVERTISING, 2),
        "popads.net" to TrackerAttribution("PopAds", TrackerCategory.ANNOYANCE, 3),
        "propellerads.com" to TrackerAttribution("PropellerAds", TrackerCategory.ANNOYANCE, 3),
        "adsterra.com" to TrackerAttribution("Adsterra", TrackerCategory.ADVERTISING, 3),

        // Product Analytics & Telemetry
        "mixpanel.com" to TrackerAttribution("Mixpanel", TrackerCategory.ANALYTICS, 2),
        "mxpnl.com" to TrackerAttribution("Mixpanel", TrackerCategory.ANALYTICS, 2),
        "segment.io" to TrackerAttribution("Twilio Segment", TrackerCategory.ANALYTICS, 2),
        "segment.com" to TrackerAttribution("Twilio Segment", TrackerCategory.ANALYTICS, 2),
        "amplitude.com" to TrackerAttribution("Amplitude", TrackerCategory.ANALYTICS, 2),
        "posthog.com" to TrackerAttribution("PostHog", TrackerCategory.ANALYTICS, 2),
        "pendo.io" to TrackerAttribution("Pendo", TrackerCategory.ANALYTICS, 2),
        "sentry.io" to TrackerAttribution("Sentry", TrackerCategory.ANALYTICS, 1),
        "sentry-cdn.com" to TrackerAttribution("Sentry", TrackerCategory.ANALYTICS, 1),
        "newrelic.com" to TrackerAttribution("New Relic", TrackerCategory.ANALYTICS, 1),
        "nr-data.net" to TrackerAttribution("New Relic", TrackerCategory.ANALYTICS, 1),
        "browser-intake-datadoghq.com" to TrackerAttribution("Datadog", TrackerCategory.ANALYTICS, 1),
        "datadoghq-browser-agent.com" to TrackerAttribution("Datadog", TrackerCategory.ANALYTICS, 1),
        "hubspot.com" to TrackerAttribution("HubSpot", TrackerCategory.ANALYTICS, 2),
        "hs-analytics.net" to TrackerAttribution("HubSpot", TrackerCategory.ANALYTICS, 2),
        "hs-scripts.com" to TrackerAttribution("HubSpot", TrackerCategory.ANALYTICS, 2),
        "hs-banner.com" to TrackerAttribution("HubSpot", TrackerCategory.ANNOYANCE, 1),
        "hscollectedforms.net" to TrackerAttribution("HubSpot", TrackerCategory.ANALYTICS, 2),
        "scorecardresearch.com" to TrackerAttribution("Comscore", TrackerCategory.ANALYTICS, 2),
        "quantserve.com" to TrackerAttribution("Quantcast", TrackerCategory.ANALYTICS, 2),
        "quantcount.com" to TrackerAttribution("Quantcast", TrackerCategory.ANALYTICS, 2),
        "chartbeat.com" to TrackerAttribution("Chartbeat", TrackerCategory.ANALYTICS, 2),
        "chartbeat.net" to TrackerAttribution("Chartbeat", TrackerCategory.ANALYTICS, 2),
        "cloudflareinsights.com" to TrackerAttribution("Cloudflare", TrackerCategory.ANALYTICS, 1),
        "plausible.io" to TrackerAttribution("Plausible", TrackerCategory.ANALYTICS, 1),
        "usefathom.com" to TrackerAttribution("Fathom", TrackerCategory.ANALYTICS, 1),
        "umami.is" to TrackerAttribution("Umami", TrackerCategory.ANALYTICS, 1),
        "mc.yandex.ru" to TrackerAttribution("Yandex", TrackerCategory.ANALYTICS, 3),
        "mc.yandex.com" to TrackerAttribution("Yandex", TrackerCategory.ANALYTICS, 3),
        "branch.io" to TrackerAttribution("Branch", TrackerCategory.ANALYTICS, 2),
        "adjust.com" to TrackerAttribution("Adjust", TrackerCategory.ANALYTICS, 2),
        "appsflyer.com" to TrackerAttribution("AppsFlyer", TrackerCategory.ANALYTICS, 2),
        "braze.com" to TrackerAttribution("Braze", TrackerCategory.ANALYTICS, 2),
        "onesignal.com" to TrackerAttribution("OneSignal", TrackerCategory.ANNOYANCE, 2),
        "tealiumiq.com" to TrackerAttribution("Tealium", TrackerCategory.ANALYTICS, 2),
        "tiqcdn.com" to TrackerAttribution("Tealium", TrackerCategory.ANALYTICS, 2),
        "optimizely.com" to TrackerAttribution("Optimizely", TrackerCategory.ANALYTICS, 2),
        "rudderstack.com" to TrackerAttribution("RudderStack", TrackerCategory.ANALYTICS, 2),
        "rudderlabs.com" to TrackerAttribution("RudderStack", TrackerCategory.ANALYTICS, 2),
        "analytics.yahoo.com" to TrackerAttribution("Yahoo", TrackerCategory.ANALYTICS, 2),
        "ads.yahoo.com" to TrackerAttribution("Yahoo", TrackerCategory.ADVERTISING, 2),

        // Consent & Annoyance Walls
        "onetrust.com" to TrackerAttribution("OneTrust", TrackerCategory.ANNOYANCE, 1),
        "cookielaw.org" to TrackerAttribution("OneTrust", TrackerCategory.ANNOYANCE, 1),
        "cookiebot.com" to TrackerAttribution("Cookiebot", TrackerCategory.ANNOYANCE, 1),
        "trustarc.com" to TrackerAttribution("TrustArc", TrackerCategory.ANNOYANCE, 1),
        "didomi.io" to TrackerAttribution("Didomi", TrackerCategory.ANNOYANCE, 1),
        "usercentrics.eu" to TrackerAttribution("Usercentrics", TrackerCategory.ANNOYANCE, 1),
        "intercom.io" to TrackerAttribution("Intercom", TrackerCategory.ANNOYANCE, 1),
        "zendesk.com" to TrackerAttribution("Zendesk", TrackerCategory.ANNOYANCE, 1),

        // Cryptominers
        "coinhive.com" to TrackerAttribution("Coinhive", TrackerCategory.CRYPTOMINER, 3),
        "coin-hive.com" to TrackerAttribution("Coinhive", TrackerCategory.CRYPTOMINER, 3),
        "cryptoloot.pro" to TrackerAttribution("CryptoLoot", TrackerCategory.CRYPTOMINER, 3),
        "coinimp.com" to TrackerAttribution("CoinIMP", TrackerCategory.CRYPTOMINER, 3),
        "jsecoin.com" to TrackerAttribution("JSEcoin", TrackerCategory.CRYPTOMINER, 3)
    )

    fun attribute(
        trackerHost: String,
        fallbackCategory: TrackerCategory = TrackerCategory.ANALYTICS
    ): TrackerAttribution {
        val norm = trackerHost.lowercase(Locale.ROOT).trim().removePrefix("www.").trimEnd('.')
        if (norm.isBlank()) {
            return TrackerAttribution("Unknown Tracker", fallbackCategory, 2)
        }
        COMPANY_OWNERSHIP[norm]?.let { return it }
        var dot = norm.indexOf('.')
        while (dot != -1 && dot + 1 < norm.length) {
            val suffix = norm.substring(dot + 1)
            COMPANY_OWNERSHIP[suffix]?.let { return it }
            dot = norm.indexOf('.', dot + 1)
        }
        val inferredName = inferReadableEntity(norm)
        val risk = when (fallbackCategory) {
            TrackerCategory.CRYPTOMINER, TrackerCategory.FINGERPRINTING -> 3
            TrackerCategory.ADVERTISING, TrackerCategory.SOCIAL -> 2
            else -> 1
        }
        return TrackerAttribution(inferredName, fallbackCategory, risk)
    }

    private fun inferReadableEntity(host: String): String {
        val parts = host.split('.').filter { it.isNotBlank() }
        val core = when {
            parts.size >= 3 && parts.last().length == 2 && parts[parts.size - 2] in setOf("co", "com", "org", "net") ->
                parts[parts.size - 3]
            parts.size >= 2 -> parts[parts.size - 2]
            else -> parts.firstOrNull().orEmpty()
        }
        return core
            .replace('-', ' ')
            .replace('_', ' ')
            .split(' ')
            .filter { it.isNotBlank() }
            .joinToString(" ") { word -> word.replaceFirstChar { it.uppercase(Locale.ROOT) } }
            .ifBlank { host }
    }

    /**
     * Computes a real-time Privacy Grade (A+ through F) for the active site
     * based on HTTPS encryption, Shield protection status, blocked vs unblocked trackers,
     * high-risk fingerprinting/cryptominer scripts, and link/popup hygiene.
     */
    fun computePrivacyGrade(
        isSecure: Boolean,
        isSiteProtected: Boolean,
        records: Collection<SiteTrackerRecord>,
        strippedParamsCount: Int = 0,
        popupsBlockedCount: Int = 0
    ): SitePrivacyGrade {
        var score = 100
        if (!isSecure) score -= 28

        val uniqueCompanies = records.map { it.company }.distinct().size
        val blockedCount = records.sumOf { it.blockedHits }
        val allowedCount = records.sumOf { it.allowedHits }
        val hasFingerprinting = records.any { it.category == TrackerCategory.FINGERPRINTING }
        val hasCryptominer = records.any { it.category == TrackerCategory.CRYPTOMINER }

        if (!isSiteProtected) {
            score -= 30
        }
        if (allowedCount > 0) {
            // Unblocked trackers allowed via per-site exception reduce active privacy score
            score -= (allowedCount * 4).coerceAtMost(28)
        }
        // Heavy tracking sites still lose slight points for aggressive tracking attempts,
        // though active blocking mitigates most of the penalty.
        if (isSiteProtected) {
            score -= (uniqueCompanies * 2).coerceAtMost(14)
            if (hasFingerprinting) score -= 4
            if (hasCryptominer) score -= 6
        } else {
            score -= (uniqueCompanies * 6).coerceAtMost(35)
            if (hasFingerprinting) score -= 12
            if (hasCryptominer) score -= 20
        }

        val clamped = score.coerceIn(0, 100)
        val letter = when {
            clamped >= 96 && isSecure && isSiteProtected -> "A+"
            clamped >= 86 -> "A"
            clamped >= 72 -> "B"
            clamped >= 56 -> "C"
            clamped >= 38 -> "D"
            else -> "F"
        }
        val label = when (letter) {
            "A+" -> "Excellent Privacy"
            "A" -> "Strong Protection"
            "B" -> "Protected"
            "C" -> "Moderate Exposure"
            "D" -> "High Tracking Risk"
            else -> "Unprotected"
        }
        val summary = when {
            !isSiteProtected -> "Shield is paused for this site — trackers are allowed to run."
            !isSecure -> "Connection is unencrypted HTTP. Avoid entering sensitive information."
            blockedCount == 0 && strippedParamsCount == 0 && popupsBlockedCount == 0 ->
                "Clean HTTPS connection with zero trackers detected so far."
            else -> buildString {
                append("Fevro blocked ")
                append(blockedCount)
                append(if (blockedCount == 1) " tracker request" else " tracker requests")
                if (uniqueCompanies > 0) {
                    append(" across ")
                    append(uniqueCompanies)
                    append(if (uniqueCompanies == 1) " company" else " companies")
                }
                if (allowedCount > 0) {
                    append(" ($allowedCount allowed by rule)")
                }
                append(".")
            }
        }
        return SitePrivacyGrade(letter = letter, score = clamped, label = label, summary = summary)
    }
}
