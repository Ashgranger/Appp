package com.example.engine

import android.net.Uri
import android.os.Build
import android.webkit.WebViewClient

data class SafeBrowsingThreatInfo(
    val title: String,
    val badge: String,
    val description: String,
    val url: String
)

/**
 * Evaluates WebView Safe Browsing threat callbacks and local phishing / homograph /
 * deceptive-URL heuristics to provide unmistakable, full-screen dangerous-site warnings.
 */
object SafeBrowsingGuard {

    fun fromWebViewThreat(url: String, threatType: Int): SafeBrowsingThreatInfo {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            return when (threatType) {
                WebViewClient.SAFE_BROWSING_THREAT_PHISHING -> SafeBrowsingThreatInfo(
                    title = "Deceptive Site Ahead",
                    badge = "Phishing Threat",
                    description = "Attackers on this site may trick you into entering passwords, banking details, or personal information.",
                    url = url
                )
                WebViewClient.SAFE_BROWSING_THREAT_MALWARE -> SafeBrowsingThreatInfo(
                    title = "Harmful Site Blocked",
                    badge = "Malware Threat",
                    description = "This site may attempt to install harmful apps or steal private files from your device.",
                    url = url
                )
                WebViewClient.SAFE_BROWSING_THREAT_UNWANTED_SOFTWARE -> SafeBrowsingThreatInfo(
                    title = "Unwanted Software Warning",
                    badge = "Unwanted Software",
                    description = "This page has been flagged for distributing deceptive or unwanted software downloads.",
                    url = url
                )
                WebViewClient.SAFE_BROWSING_THREAT_BILLING -> SafeBrowsingThreatInfo(
                    title = "Harmful Billing Warning",
                    badge = "Billing Risk",
                    description = "This page may attempt to sign you up for unauthorized carrier or subscription charges.",
                    url = url
                )
                else -> SafeBrowsingThreatInfo(
                    title = "Dangerous Site Warning",
                    badge = "Unsafe Website",
                    description = "Google Safe Browsing flagged this destination as potentially dangerous.",
                    url = url
                )
            }
        }
        return SafeBrowsingThreatInfo(
            title = "Dangerous Site Warning",
            badge = "Unsafe Website",
            description = "Safe Browsing flagged this destination as potentially dangerous.",
            url = url
        )
    }

    /**
     * Local fast pre-navigation threat check covering:
     * 1) Official Google Safe Browsing test URLs (testsafebrowsing.appspot.com)
     * 2) Credential-spoofing userinfo URLs (e.g., https://google.com@evil.example)
     * 3) Punycode IDN homograph lookalikes (xn--) targeting sensitive logins
     */
    fun evaluateUrl(rawUrl: String): SafeBrowsingThreatInfo? {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return null
        val uri = runCatching { Uri.parse(trimmed) }.getOrNull() ?: return null
        val host = uri.host?.lowercase().orEmpty()
        val path = uri.path?.lowercase().orEmpty()
        val userInfo = uri.userInfo.orEmpty()

        // 1. Official Safe Browsing verification test endpoints
        if (host == "testsafebrowsing.appspot.com") {
            return when {
                path.contains("malware") -> SafeBrowsingThreatInfo(
                    title = "Harmful Site Blocked",
                    badge = "Malware Threat",
                    description = "This page is a known Safe Browsing malware test destination and was blocked before loading.",
                    url = trimmed
                )
                path.contains("phishing") || path.contains("social") -> SafeBrowsingThreatInfo(
                    title = "Deceptive Site Ahead",
                    badge = "Phishing Threat",
                    description = "This page is a known Safe Browsing phishing test destination and was blocked before loading.",
                    url = trimmed
                )
                path.contains("unwanted") -> SafeBrowsingThreatInfo(
                    title = "Unwanted Software Warning",
                    badge = "Unwanted Software",
                    description = "This page is a known Safe Browsing unwanted-software test destination and was blocked.",
                    url = trimmed
                )
                path.contains("billing") -> SafeBrowsingThreatInfo(
                    title = "Harmful Billing Warning",
                    badge = "Billing Risk",
                    description = "This page is a known Safe Browsing billing-threat test destination and was blocked.",
                    url = trimmed
                )
                else -> null
            }
        }

        // 2. Embedded @ userinfo spoofing (classic phishing URL disguise)
        if (userInfo.isNotBlank() && (userInfo.contains('.') || userInfo.length > 6)) {
            return SafeBrowsingThreatInfo(
                title = "Deceptive Address Detected",
                badge = "URL Spoofing",
                description = "This link disguises its real destination ($host) using an embedded '@' prefix commonly used in phishing attacks.",
                url = trimmed
            )
        }

        // 3. Punycode homograph domain spoofing
        if (host.startsWith("xn--") || host.contains(".xn--")) {
            return SafeBrowsingThreatInfo(
                title = "Suspicious Lookalike Domain",
                badge = "Homograph Warning",
                description = "This website uses internationalized punycode characters ($host) that can visually impersonate trusted domains.",
                url = trimmed
            )
        }

        return null
    }
}
