package com.fevro.browser.engine

import android.net.Uri
import android.webkit.WebViewClient
import java.net.IDN
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

data class SafeBrowsingThreatInfo(
    val url: String,
    val title: String,
    val description: String,
    val badge: String,
    val isCryptoOrScam: Boolean = false,
    val flaggedReason: String = ""
)

/**
 * Multi-layered Safe Browsing + Crypto & Scam Shield analyzer.
 * Combines Android WebView Safe Browsing verdicts with real-time heuristics for:
 * - Wallet-drainer contracts & malicious token-approval pages
 * - Fake crypto airdrops, claim pages, and seed-phrase harvesters
 * - Lookalike / typosquatting domains (Levenshtein + confusable homoglyphs)
 * - Malware & credential phishing patterns
 */
object SafeBrowsingGuard {

    private val KNOWN_MALICIOUS_TEST_HOSTS = setOf(
        "testsafebrowsing.appspot.com",
        "malware.testing.google.test",
        "phishing.testing.google.test",
        "unwanted.testing.google.test",
        "ianfette.org"
    )

    private val KNOWN_CRYPTO_SCAM_HOSTS = setOf(
        "metamask-wallet-sync.com",
        "uniswap-airdrop-claim.com",
        "phantom-claim-drop.com",
        "ledger-live-verify.com",
        "opensea-free-mint.com",
        "coinbase-reward-claim.com",
        "binance-giveaway-live.com",
        "eth-airdrop-claim.io",
        "sol-claim-bonus.io",
        "walletconnect-rectify.com",
        "dapp-node-rectify.com"
    )

    /** Official trusted root domains for popular wallets, DeFi, exchanges, and major brands. */
    private val PROTECTED_BRANDS: Map<String, Set<String>> = mapOf(
        "metamask" to setOf("metamask.io"),
        "uniswap" to setOf("uniswap.org"),
        "coinbase" to setOf("coinbase.com"),
        "binance" to setOf("binance.com", "binance.us"),
        "phantom" to setOf("phantom.app", "phantom.com"),
        "opensea" to setOf("opensea.io"),
        "ledger" to setOf("ledger.com"),
        "trezor" to setOf("trezor.io"),
        "trustwallet" to setOf("trustwallet.com"),
        "walletconnect" to setOf("walletconnect.com", "walletconnect.org", "reown.com"),
        "etherscan" to setOf("etherscan.io"),
        "pancakeswap" to setOf("pancakeswap.finance"),
        "aave" to setOf("aave.com"),
        "lido" to setOf("lido.fi"),
        "kraken" to setOf("kraken.com"),
        "bybit" to setOf("bybit.com"),
        "jupiter" to setOf("jup.ag"),
        "raydium" to setOf("raydium.io"),
        "polymarket" to setOf("polymarket.com"),
        "hyperliquid" to setOf("hyperliquid.xyz"),
        "dydx" to setOf("dydx.exchange", "dydx.trade"),
        "gmx" to setOf("gmx.io"),
        "drift" to setOf("drift.trade"),
        "vertex" to setOf("vertexprotocol.com"),
        "aevo" to setOf("aevo.xyz"),
        "lighter" to setOf("lighter.xyz"),
        "paradex" to setOf("paradex.trade"),
        "kalshi" to setOf("kalshi.com"),
        "tradingview" to setOf("tradingview.com"),
        "dexscreener" to setOf("dexscreener.com"),
        "github" to setOf("github.com", "github.dev", "vscode.dev", "codespaces.new"),
        "revoke" to setOf("revoke.cash"),
        "paypal" to setOf("paypal.com", "paypal.me", "paypal.co.uk", "paypal.de", "paypal.fr", "paypal.ca", "paypal.com.au"),
        "google" to setOf(
            "google.com", "google.co.in", "google.co.uk", "google.de", "google.fr", "google.ca",
            "google.co.jp", "google.com.au", "google.com.br", "google.es", "google.it", "google.nl",
            "googleapis.com", "googleusercontent.com", "gstatic.com"
        ),
        "apple" to setOf("apple.com", "icloud.com"),
        "microsoft" to setOf("microsoft.com", "live.com", "office.com", "outlook.com"),
        "amazon" to setOf(
            "amazon.com", "amazon.in", "amazon.co.uk", "amazon.de", "amazon.fr", "amazon.ca",
            "amazon.co.jp", "amazon.com.au", "amazon.es", "amazon.it", "amazon.nl", "amazon.com.br",
            "amazon.sg", "amazon.ae", "aws.amazon.com"
        ),
        "netflix" to setOf("netflix.com"),
        "instagram" to setOf("instagram.com"),
        "facebook" to setOf("facebook.com"),
        "whatsapp" to setOf("whatsapp.com")
    )

    private val OFFICIAL_MULTI_REGION_BRANDS = setOf("google", "amazon", "paypal", "ebay")
    private val STANDARD_COUNTRY_TLDS = setOf(
        "de", "fr", "it", "es", "nl", "be", "ch", "at", "se", "no", "dk", "fi", "pl", "pt", "ie",
        "ca", "au", "nz", "jp", "kr", "sg", "in", "br", "mx", "ar", "cl", "ae", "sa", "tr", "za",
        "co.uk", "co.in", "co.jp", "co.kr", "co.nz", "co.za", "com.au", "com.br", "com.mx", "com.sg", "com.tr"
    )

    private val DRAINER_KEYWORDS = listOf(
        "wallet-drainer", "drainer", "setapprovalforall", "approve-all", "permit2-claim",
        "claim-airdrop", "airdrop-claim", "claim-reward", "claim-tokens", "claim-drop",
        "free-mint", "mint-now", "wallet-rectify", "rectify-wallet", "dapp-sync",
        "wallet-sync", "sync-node", "seed-phrase", "recovery-phrase", "validate-wallet",
        "connect-claim", "bonus-eth", "eth-giveaway", "btc-giveaway", "sol-airdrop",
        "usdt-claim", "airdrop-live", "claim-nft"
    )

    private val CRYPTO_BRAND_TOKENS = setOf(
        "metamask", "uniswap", "coinbase", "binance", "phantom", "opensea",
        "ledger", "trezor", "trustwallet", "walletconnect", "etherscan",
        "pancakeswap", "aave", "lido", "kraken", "bybit", "raydium", "solflare", "rabby"
    )

    private val SUSPICIOUS_SCAM_TLDS = setOf(
        ".xyz", ".top", ".click", ".vip", ".icu", ".buzz", ".shop", ".cfd", ".sbs", ".pw", ".tk", ".ml", ".ga", ".cf"
    )

    private val PHISHING_KEYWORDS = listOf(
        "login-verify", "verify-account", "secure-banking", "account-suspended",
        "confirm-wallet", "update-kyc", "signin-security", "paypal-verify",
        "apple-id-verify", "google-security-alert", "bank-verify", "password-reset-urgent"
    )

    private val MALWARE_APK_PATTERNS = listOf(
        "trojan", "spyware", "crack-mod", "keygen", "ransom", "payload.apk", "stealer"
    )

    fun evaluateUrl(url: String): SafeBrowsingThreatInfo? {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        // Strip trailing FQDN dots (e.g. "metamask-wallet-sync.com.") so trailing-dot URLs cannot bypass rules
        val rawHost = uri.host?.lowercase(Locale.ROOT)?.trim()?.trimEnd('.').orEmpty()
        if (rawHost.isBlank()) return null
        val host = rawHost.removePrefix("www.")
        val baseDomain = extractRegistrableDomain(host)
        val fullLower = url.lowercase(Locale.ROOT)
        val pathAndQuery = (uri.encodedPath.orEmpty() + "?" + uri.encodedQuery.orEmpty()).lowercase(Locale.ROOT)

        // 1. Standard Safe Browsing test URLs
        if (rawHost in KNOWN_MALICIOUS_TEST_HOSTS ||
            (rawHost == "testsafebrowsing.appspot.com" && pathAndQuery.contains("/s/"))
        ) {
            return SafeBrowsingThreatInfo(
                url = url,
                title = "Dangerous Site Ahead",
                description = "Fevro Safe Browsing detected a deceptive or harmful page designed to steal personal data or install malware.",
                badge = "Safe Browsing Alert",
                flaggedReason = "Listed in Safe Browsing threat database."
            )
        }

        // 2. Known wallet-drainer / scam domains
        if (host in KNOWN_CRYPTO_SCAM_HOSTS || baseDomain in KNOWN_CRYPTO_SCAM_HOSTS) {
            return SafeBrowsingThreatInfo(
                url = url,
                title = "This contract or site is flagged",
                description = "Fevro Crypto & Scam Shield flagged this domain as a known wallet-drainer or fraudulent claim site. Connecting a wallet or signing transactions here may permanently drain your funds.",
                badge = "Crypto & Scam Shield",
                isCryptoOrScam = true,
                flaggedReason = "Known wallet-drainer or fake crypto claim domain ($baseDomain)."
            )
        }

        // 3. Wallet-drainer / fake airdrop / seed-phrase harvester patterns (skip official trusted domains)
        val isTrustedBrandDomain = isOfficialBrandDomain(host, baseDomain)
        if (!isTrustedBrandDomain) {
            val matchedDrainer = DRAINER_KEYWORDS.firstOrNull { kw ->
                host.contains(kw) || pathAndQuery.contains(kw)
            }
            if (matchedDrainer != null) {
                return SafeBrowsingThreatInfo(
                    url = url,
                    title = "This contract or site is flagged",
                    description = "This page matches high-risk wallet-drainer, fake airdrop, or seed-phrase theft patterns. Do not connect your wallet, sign approvals, or enter recovery words.",
                    badge = "Wallet Drainer & Scam Shield",
                    isCryptoOrScam = true,
                    flaggedReason = "Flagged high-risk pattern detected: \"$matchedDrainer\" on unverified host $baseDomain."
                )
            }

            // Crypto brand impersonation on unofficial hosts (only inspect host so legitimate
            // trading pairs like /trade/AAVE or prediction markets about Coinbase/Binance never false-trigger)
            val matchedCryptoBrand = CRYPTO_BRAND_TOKENS.firstOrNull { brand ->
                host.contains(brand)
            }
            if (matchedCryptoBrand != null) {
                val hasRiskyTld = SUSPICIOUS_SCAM_TLDS.any { host.endsWith(it) }
                val hasLure = listOf("airdrop", "claim", "mint", "connect", "reward", "giveaway", "bonus", "verify", "sync", "rectify", "support")
                    .any { host.contains(it) || pathAndQuery.contains(it) }
                if (hasRiskyTld || hasLure) {
                    return SafeBrowsingThreatInfo(
                        url = url,
                        title = "This contract or site is flagged",
                        description = "This site appears to impersonate ${matchedCryptoBrand.replaceFirstChar { it.uppercase() }} with an unofficial domain or lure page. Attackers use pages like this to trick users into signing token-draining approvals.",
                        badge = "Fake Airdrop / Impersonation",
                        isCryptoOrScam = true,
                        flaggedReason = "Unofficial host ($baseDomain) impersonating $matchedCryptoBrand."
                    )
                }
            }

            // 4. Lookalike / typosquatting domain detector (Levenshtein distance 1–2 + homoglyph normalization)
            val unicodeBase = runCatching { IDN.toUnicode(baseDomain) }.getOrDefault(baseDomain).lowercase(Locale.ROOT)
            val sld = unicodeBase.substringBefore('.')
            val normalizedSld = normalizeConfusables(sld)
            if (sld.length >= 4) {
                for ((brand, officialDomains) in PROTECTED_BRANDS) {
                    if (isOfficialBrandMatch(host, baseDomain, brand, officialDomains)) continue
                    if (normalizedSld == brand && sld != brand) {
                        return lookalikeThreat(url, baseDomain, brand, officialDomains.first())
                    }
                    val maxDist = if (brand.length >= 7) 2 else 1
                    if (abs(normalizedSld.length - brand.length) <= maxDist) {
                        val dist = levenshtein(normalizedSld, brand)
                        if (dist in 1..maxDist) {
                            return lookalikeThreat(url, baseDomain, brand, officialDomains.first())
                        }
                    }
                    // Catch brand-as-subdomain phishing like paypal.evil.com, but allow official ccTLD domains
                    val labels = host.split('.')
                    val baseLabels = baseDomain.split('.')
                    val subdomainLabels = if (labels.size > baseLabels.size) labels.dropLast(baseLabels.size) else emptyList()
                    if (brand in subdomainLabels) {
                        return lookalikeThreat(url, baseDomain, brand, officialDomains.first())
                    }
                }
            }
        }

        // 5. Credential-in-URL phishing (https://google.com@evil.com)
        if (!uri.userInfo.isNullOrBlank()) {
            return SafeBrowsingThreatInfo(
                url = url,
                title = "This contract or site is flagged",
                description = "This link uses a deceptive URL format (@ credential trick) commonly used to disguise phishing and scam sites.",
                badge = "Lookalike URL Blocked",
                isCryptoOrScam = true,
                flaggedReason = "Deceptive embedded user-info trick detected in URL."
            )
        }

        // 6. Punycode / IDN mixed-script or brand-homograph impersonation (allows legitimate single-script IDNs like münchen.de)
        if (rawHost.contains("xn--")) {
            val decodedHost = runCatching { IDN.toUnicode(rawHost) }.getOrDefault(rawHost)
            val decodedSld = extractRegistrableDomain(decodedHost.removePrefix("www.")).substringBefore('.')
            val normalizedDecodedSld = normalizeConfusables(decodedSld)
            val hasMixedScript = hasSuspiciousMixedScripts(decodedHost)
            val mimicsProtectedBrand = PROTECTED_BRANDS.keys.any { brand ->
                normalizedDecodedSld == brand ||
                    (abs(normalizedDecodedSld.length - brand.length) <= 1 && levenshtein(normalizedDecodedSld, brand) <= 1)
            }
            if (hasMixedScript || mimicsProtectedBrand) {
                return SafeBrowsingThreatInfo(
                    url = url,
                    title = "This contract or site is flagged",
                    description = "This domain uses mixed-script or lookalike internationalized characters ($rawHost) commonly used in homograph phishing attacks.",
                    badge = "Lookalike Homograph Shield",
                    isCryptoOrScam = true,
                    flaggedReason = "Deceptive internationalized homograph host ($rawHost)."
                )
            }
        }

        // 7. Generic phishing keyword heuristics
        if (!isTrustedBrandDomain && PHISHING_KEYWORDS.any { fullLower.contains(it) }) {
            return SafeBrowsingThreatInfo(
                url = url,
                title = "This contract or site is flagged",
                description = "This page displays patterns associated with credential-harvesting phishing sites trying to steal your logins or financial info.",
                badge = "Phishing Protection",
                isCryptoOrScam = true,
                flaggedReason = "Suspicious credential-harvesting pattern in URL."
            )
        }

        // 8. Malware download patterns
        if (MALWARE_APK_PATTERNS.any { fullLower.contains(it) }) {
            return SafeBrowsingThreatInfo(
                url = url,
                title = "Harmful Download / Malware Warning",
                description = "This URL matches known malicious software distribution patterns that could harm your Android device.",
                badge = "Malware Protection",
                flaggedReason = "Suspicious malware payload pattern detected."
            )
        }

        return null
    }

    private fun lookalikeThreat(url: String, fakeDomain: String, brand: String, officialDomain: String): SafeBrowsingThreatInfo {
        val displayBrand = brand.replaceFirstChar { it.uppercase() }
        return SafeBrowsingThreatInfo(
            url = url,
            title = "This contract or site is flagged",
            description = "Lookalike domain detected! \"$fakeDomain\" closely mimics $displayBrand ($officialDomain). Scammers register lookalike domains to steal passwords and drain crypto wallets.",
            badge = "Lookalike Domain Shield",
            isCryptoOrScam = true,
            flaggedReason = "Lookalike typosquatting of official site $officialDomain."
        )
    }

    fun fromWebViewThreat(url: String, threatType: Int): SafeBrowsingThreatInfo {
        return when (threatType) {
            WebViewClient.SAFE_BROWSING_THREAT_MALWARE -> SafeBrowsingThreatInfo(
                url = url,
                title = "Malware Ahead",
                description = "Google Safe Browsing flagged this page for distributing harmful software that may compromise your device or data.",
                badge = "Malware Blocked",
                flaggedReason = "Flagged by Safe Browsing for malware distribution."
            )
            WebViewClient.SAFE_BROWSING_THREAT_PHISHING -> SafeBrowsingThreatInfo(
                url = url,
                title = "This contract or site is flagged",
                description = "Safe Browsing identified this page as a deceptive site that may trick you into revealing passwords, wallet keys, or payment details.",
                badge = "Deceptive / Phishing Site",
                isCryptoOrScam = true,
                flaggedReason = "Flagged by Safe Browsing as a deceptive phishing site."
            )
            WebViewClient.SAFE_BROWSING_THREAT_UNWANTED_SOFTWARE -> SafeBrowsingThreatInfo(
                url = url,
                title = "Harmful Software Warning",
                description = "This site may attempt to install deceptive or unwanted software on your device.",
                badge = "Unwanted Software",
                flaggedReason = "Flagged by Safe Browsing for unwanted software."
            )
            WebViewClient.SAFE_BROWSING_THREAT_BILLING -> SafeBrowsingThreatInfo(
                url = url,
                title = "This contract or site is flagged",
                description = "This page may attempt unauthorized mobile billing or hidden subscription charges.",
                badge = "Billing Scam Warning",
                isCryptoOrScam = true,
                flaggedReason = "Flagged by Safe Browsing for deceptive billing."
            )
            else -> SafeBrowsingThreatInfo(
                url = url,
                title = "This contract or site is flagged",
                description = "Safe Browsing flagged this page as unsafe. Returning to safety is strongly recommended.",
                badge = "Safe Browsing Alert",
                isCryptoOrScam = true,
                flaggedReason = "Flagged as unsafe by Safe Browsing."
            )
        }
    }

    private fun isOfficialBrandDomain(host: String, baseDomain: String): Boolean {
        return PROTECTED_BRANDS.entries.any { (brand, officialDomains) ->
            isOfficialBrandMatch(host, baseDomain, brand, officialDomains)
        }
    }

    private fun isOfficialBrandMatch(
        host: String,
        baseDomain: String,
        brand: String,
        officialDomains: Set<String>
    ): Boolean {
        if (baseDomain in officialDomains || host in officialDomains) return true
        if (officialDomains.any { host.endsWith(".$it") }) return true
        if (brand in OFFICIAL_MULTI_REGION_BRANDS) {
            val sld = baseDomain.substringBefore('.')
            val tld = baseDomain.substringAfter('.', "")
            if (sld == brand && tld in STANDARD_COUNTRY_TLDS) return true
        }
        return false
    }

    private fun hasSuspiciousMixedScripts(unicodeHost: String): Boolean {
        for (label in unicodeHost.split('.')) {
            var hasLatin = false
            var hasCyrillic = false
            var hasGreek = false
            for (ch in label) {
                if (!ch.isLetter()) continue
                val block = Character.UnicodeBlock.of(ch)
                when {
                    block == Character.UnicodeBlock.BASIC_LATIN ||
                        block == Character.UnicodeBlock.LATIN_1_SUPPLEMENT ||
                        block == Character.UnicodeBlock.LATIN_EXTENDED_A ||
                        block == Character.UnicodeBlock.LATIN_EXTENDED_B -> hasLatin = true
                    block == Character.UnicodeBlock.CYRILLIC ||
                        block == Character.UnicodeBlock.CYRILLIC_SUPPLEMENTARY -> hasCyrillic = true
                    block == Character.UnicodeBlock.GREEK ||
                        block == Character.UnicodeBlock.GREEK_EXTENDED -> hasGreek = true
                }
            }
            if ((hasLatin && hasCyrillic) || (hasLatin && hasGreek) || (hasCyrillic && hasGreek)) {
                return true
            }
        }
        return false
    }

    private fun extractRegistrableDomain(host: String): String {
        val parts = host.split('.').filter { it.isNotBlank() }
        if (parts.size <= 2) return host
        val lastTwo = "${parts[parts.size - 2]}.${parts.last()}"
        val commonTwoPartTlds = setOf("co.uk", "co.in", "com.au", "co.jp", "com.br", "org.uk", "co.kr", "co.nz", "com.mx", "com.sg")
        return if (lastTwo in commonTwoPartTlds && parts.size >= 3) {
            "${parts[parts.size - 3]}.$lastTwo"
        } else {
            lastTwo
        }
    }

    private fun normalizeConfusables(input: String): String {
        val mapped = buildString(input.length) {
            for (ch in input.lowercase(Locale.ROOT)) {
                append(
                    when (ch) {
                        // Cyrillic homoglyphs
                        '\u0430' -> 'a' // а
                        '\u0435' -> 'e' // е
                        '\u043E' -> 'o' // о
                        '\u0440' -> 'p' // р
                        '\u0441' -> 'c' // с
                        '\u0443' -> 'y' // у
                        '\u0445' -> 'x' // х
                        '\u0456' -> 'i' // і
                        '\u0458' -> 'j' // ј
                        '\u0455' -> 's' // ѕ
                        '\u0475' -> 'v' // ѵ
                        '\u043A' -> 'k' // к
                        // Greek homoglyphs
                        '\u03B1' -> 'a' // α
                        '\u03BF' -> 'o' // ο
                        '\u03B5' -> 'e' // ε
                        '\u03C1' -> 'p' // ρ
                        '\u03BD' -> 'v' // ν
                        '\u03B9' -> 'i' // ι
                        '\u03BA' -> 'k' // κ
                        '\u03C4' -> 't' // τ
                        else -> ch
                    }
                )
            }
        }
        return mapped
            .replace("rn", "m")
            .replace("vv", "w")
            .replace('0', 'o')
            .replace('1', 'l')
            .replace('3', 'e')
            .replace('4', 'a')
            .replace('5', 's')
            .replace('7', 't')
            .replace('-', ' ')
            .replace(" ", "")
    }

    private fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[b.length]
    }
}
