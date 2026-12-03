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

        // 4. Crypto & Wallet-Connect Phishing Guard (runs locally on all devices, including Fire OS)
        evaluateCryptoWalletPhishing(host, path, trimmed)?.let { return it }

        return null
    }

    private val officialCryptoBrands: Map<String, Set<String>> = mapOf(
        "metamask" to setOf("metamask.io"),
        "phantom" to setOf("phantom.app", "phantom.com"),
        "trustwallet" to setOf("trustwallet.com"),
        "ledger" to setOf("ledger.com", "ledgerlive.com"),
        "trezor" to setOf("trezor.io"),
        "coinbase" to setOf("coinbase.com"),
        "binance" to setOf("binance.com", "binance.us", "bnbchain.org"),
        "uniswap" to setOf("uniswap.org"),
        "walletconnect" to setOf("walletconnect.com", "walletconnect.network", "reown.com"),
        "opensea" to setOf("opensea.io"),
        "exodus" to setOf("exodus.com"),
        "rabby" to setOf("rabby.io"),
        "keplr" to setOf("keplr.app"),
        "solflare" to setOf("solflare.com"),
        "pancakeswap" to setOf("pancakeswap.finance"),
        "etherscan" to setOf("etherscan.io"),
        "kraken" to setOf("kraken.com"),
        "bybit" to setOf("bybit.com")
    )

    private val cryptoScamKeywords = listOf(
        "wallet-connect",
        "walletconnect",
        "connect-wallet",
        "connectwallet",
        "verify-wallet",
        "sync-wallet",
        "restore-wallet",
        "recover-wallet",
        "seed-phrase",
        "seedphrase",
        "claim-airdrop",
        "airdrop-claim",
        "dapp-rectify",
        "dapp-sync",
        "rectify-node",
        "validate-wallet",
        "drain-protect"
    )

    private val highRiskScamTlds = setOf(
        ".xyz", ".top", ".click", ".vip", ".icu", ".shop", ".site", ".online", ".live", ".cc", ".buzz", ".work", ".cfd", ".sbs"
    )

    private fun hostMatchesOfficialDomain(host: String, officialDomains: Set<String>): Boolean {
        val clean = host.removePrefix("www.")
        return officialDomains.any { official ->
            clean == official || clean.endsWith(".$official")
        }
    }

    private fun evaluateCryptoWalletPhishing(
        host: String,
        path: String,
        fullUrl: String
    ): SafeBrowsingThreatInfo? {
        if (host.isBlank()) return null
        val cleanHost = host.removePrefix("www.")

        // A. Direct brand impersonation (brand name appears in host/subdomain, but domain is NOT official)
        for ((brand, officialDomains) in officialCryptoBrands) {
            if (cleanHost.contains(brand) && !hostMatchesOfficialDomain(cleanHost, officialDomains)) {
                val isHighRiskAction = cryptoScamKeywords.any { cleanHost.contains(it) || path.contains(it) } ||
                    cleanHost.contains("-") ||
                    highRiskScamTlds.any { cleanHost.endsWith(it) } ||
                    cleanHost.count { it == '.' } >= 2
                if (isHighRiskAction) {
                    return SafeBrowsingThreatInfo(
                        title = "Suspected Crypto Wallet Phishing",
                        badge = "Crypto Phishing Risk",
                        description = "This domain ($cleanHost) appears to impersonate ${brand.replaceFirstChar { it.uppercase() }}. Never enter your recovery seed phrase, private keys, or approve unknown wallet signatures here.",
                        url = fullUrl
                    )
                }
            }
        }

        // B. Classic wallet-drainer / fake airdrop / seed-phrase recovery domains
        val matchedHostScam = cryptoScamKeywords.any { cleanHost.contains(it) }
        val matchedPathScam = (path.contains("seed-phrase") || path.contains("restore-wallet") ||
            path.contains("verify-wallet") || path.contains("sync-wallet") || path.contains("claim-airdrop")) &&
            (highRiskScamTlds.any { cleanHost.endsWith(it) } || cleanHost.contains("wallet") || cleanHost.contains("dapp") || cleanHost.contains("airdrop"))

        if (matchedHostScam || matchedPathScam) {
            val isOfficialWalletConnect = hostMatchesOfficialDomain(cleanHost, officialCryptoBrands["walletconnect"].orEmpty())
            if (!isOfficialWalletConnect) {
                return SafeBrowsingThreatInfo(
                    title = "Wallet-Connect Phishing Warning",
                    badge = "Crypto Phishing Risk",
                    description = "This site ($cleanHost) matches known wallet-drainer or fake airdrop phishing patterns. Never share your 12/24-word seed phrase or sign unverified token approvals.",
                    url = fullUrl
                )
            }
        }

        return null
    }
}
