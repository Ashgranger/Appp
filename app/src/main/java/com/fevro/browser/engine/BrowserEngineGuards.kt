package com.fevro.browser.engine

import java.net.InetAddress
import java.net.URI
import java.util.Locale

/**
 * Pure-Kotlin browser engine helpers for Desktop Mode URL/User-Agent handling and
 * defense-in-depth security validation (scheme guards, HTTPS-First upgrades, redirect
 * credential isolation, sandboxed local HTML CSP wrapping, IP/SSRF validation, and
 * executable download checks).
 */
object BrowserEngineGuards {

    const val FALLBACK_CHROMIUM_VERSION = "131.0.0.0"

    private val BLOCKED_NAVIGATION_SCHEMES = setOf(
        "file",
        "content",
        "javascript",
        "data",
        "about",
        "android-app",
        "blob",
        "vbscript"
    )

    private val BLOCKED_SUBRESOURCE_SCHEMES = setOf(
        "file",
        "content",
        "android-app"
    )

    private val ALLOWED_EXTERNAL_SCHEMES = setOf(
        "mailto",
        "tel",
        "sms",
        "smsto",
        "geo",
        "market",
        "intent",
        // Messaging & payment deep links (always user-gesture gated & confirmed by default)
        "upi",
        "whatsapp",
        "tg",
        // Web3 wallet & DEX deep links (strictly user-gesture gated in shouldOverrideUrlLoading)
        "wc",
        "metamask",
        "phantom",
        "cbwallet",
        "trust",
        "rainbow",
        "rabby",
        "okx",
        "solflare",
        "backpack",
        "zerion",
        "uniswap",
        "bitkeep",
        // Cloud IDE / developer deep links (GitHub Codespaces "Open in VS Code")
        "vscode",
        "vscode-insiders"
    )

    private val DANGEROUS_DOWNLOAD_EXTENSIONS = setOf(
        ".apk",
        ".xapk",
        ".apks",
        ".apkm",
        ".dex",
        ".jar",
        ".so",
        ".sh",
        ".exe",
        ".msi",
        ".bat",
        ".scr"
    )

    private val DANGEROUS_DOWNLOAD_MIMES = setOf(
        "application/vnd.android.package-archive",
        "application/java-archive",
        "application/x-msdownload",
        "application/x-sh",
        "application/x-executable",
        "application/x-sharedlib"
    )

    private val ALLOWED_LOCAL_HTML_MIMES = setOf(
        "text/html",
        "application/xhtml+xml"
    )

    private const val RESOURCE_VIDEO_CAPTURE = "android.webkit.resource.VIDEO_CAPTURE"
    private const val RESOURCE_AUDIO_CAPTURE = "android.webkit.resource.AUDIO_CAPTURE"
    private const val RESOURCE_PROTECTED_MEDIA_ID = "android.webkit.resource.PROTECTED_MEDIA_ID"

    /** Known non-mobile infrastructure/CDN hosts starting with `m.` that must NEVER be rewritten. */
    private val NON_MOBILE_M_HOSTS = setOf(
        "m.stripe.com",
        "m.stripe.network",
        "m.media-amazon.com",
        "m.gstatic.com",
        "m.googleapis.com",
        "m.doubleclick.net",
        "m.cloudflare.com",
        "m.github.com"
    )

    /** Curated allowlist of `m.` subdomains that genuinely represent mobile web versions. */
    private val KNOWN_M_SUBDOMAIN_PARENTS = setOf(
        "youtube.com",
        "wikipedia.org",
        "facebook.com",
        "twitter.com",
        "x.com",
        "reddit.com",
        "imdb.com",
        "twitch.tv",
        "bbc.com",
        "bbc.co.uk",
        "cnn.com",
        "nytimes.com",
        "espn.com",
        "ebay.com",
        "aliexpress.com",
        "flickr.com",
        "dailymotion.com",
        "vimeo.com",
        "yelp.com",
        "craigslist.org",
        "indiatimes.com",
        "ndtv.com",
        "cricbuzz.com",
        "espncricinfo.com",
        "naver.com",
        "yahoo.com",
        "forbes.com",
        "reuters.com",
        "theguardian.com"
    )

    private val CHROME_VERSION_REGEX = Regex("""Chrome/(\d+(?:\.\d+){1,3})""")

    private const val LOCAL_HTML_CSP_META =
        "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'none'; script-src 'none'; style-src 'unsafe-inline'; img-src data:; font-src data:; media-src 'none'; connect-src 'none'; frame-src 'none'; object-src 'none'; form-action 'none'; base-uri 'none';\">"

    private val LEADING_DOCTYPE_REGEX = Regex("""^\s*(<!DOCTYPE\s+[^>]+>)""", RegexOption.IGNORE_CASE)

    fun extractChromiumVersion(defaultSystemUa: String?): String {
        if (defaultSystemUa.isNullOrBlank()) return FALLBACK_CHROMIUM_VERSION
        val match = CHROME_VERSION_REGEX.find(defaultSystemUa)
        return match?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() } ?: FALLBACK_CHROMIUM_VERSION
    }

    fun extractChromiumMajorVersion(chromiumVersion: String): String {
        return chromiumVersion.substringBefore('.').takeIf { it.all(Char::isDigit) && it.isNotEmpty() } ?: "131"
    }

    fun buildDesktopUserAgent(defaultSystemUa: String?): String {
        val chromeVer = extractChromiumVersion(defaultSystemUa)
        return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVer Safari/537.36"
    }

    fun buildMobileUserAgent(defaultSystemUa: String?): String {
        val chromeVer = extractChromiumVersion(defaultSystemUa)
        return "Mozilla/5.0 (Linux; Android 15; K) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVer Mobile Safari/537.36"
    }

    fun resolveUserAgentForProfile(
        profile: com.fevro.browser.data.UserAgentProfile,
        customUserAgent: String,
        isDesktopMode: Boolean,
        defaultSystemUa: String?
    ): String {
        val chromeVer = extractChromiumVersion(defaultSystemUa)
        return when (profile) {
            com.fevro.browser.data.UserAgentProfile.AUTO ->
                if (isDesktopMode) buildDesktopUserAgent(defaultSystemUa) else buildMobileUserAgent(defaultSystemUa)
            com.fevro.browser.data.UserAgentProfile.CHROME_ANDROID ->
                if (isDesktopMode) buildDesktopUserAgent(defaultSystemUa) else buildMobileUserAgent(defaultSystemUa)
            com.fevro.browser.data.UserAgentProfile.DESKTOP_LINUX ->
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVer Safari/537.36"
            com.fevro.browser.data.UserAgentProfile.DESKTOP_WINDOWS ->
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVer Safari/537.36"
            com.fevro.browser.data.UserAgentProfile.DESKTOP_MACOS ->
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chromeVer Safari/537.36"
            com.fevro.browser.data.UserAgentProfile.SAFARI_IPHONE ->
                "Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Mobile/15E148 Safari/604.1"
            com.fevro.browser.data.UserAgentProfile.CUSTOM -> {
                val cleaned = customUserAgent.replace(Regex("[\\r\\n]"), "").trim().take(512)
                cleaned.ifBlank {
                    if (isDesktopMode) buildDesktopUserAgent(defaultSystemUa) else buildMobileUserAgent(defaultSystemUa)
                }
            }
        }
    }

    /**
     * Rewrites mobile-specific subdomains & query flags so toggling Desktop Site genuinely loads
     * the full desktop experience on sites like YouTube, Wikipedia, Facebook, Reddit, IMDb, X, etc.,
     * without breaking non-mobile `m.` infrastructure hosts like `m.stripe.com` or `m.media-amazon.com`.
     */
    fun rewriteUrlForDesktopMode(rawUrl: String, desktopEnabled: Boolean): String {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            return trimmed
        }
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return trimmed
        val host = uri.host?.lowercase(Locale.US)?.trimEnd('.') ?: return trimmed

        var newHost = host
        val queryPairs = parseQueryPairs(uri.rawQuery).toMutableList()
        var queryChanged = false

        if (desktopEnabled) {
            if (host in NON_MOBILE_M_HOSTS) {
                return trimmed
            }
            when {
                host == "m.youtube.com" || host == "mobile.youtube.com" -> {
                    newHost = "www.youtube.com"
                    queryChanged = upsertQueryParam(queryPairs, "app", "desktop") || queryChanged
                }
                host == "www.youtube.com" || host == "youtube.com" -> {
                    val hasMobileAppParam = queryPairs.any { (k, v) ->
                        k.equals("app", ignoreCase = true) && v.equals("m", ignoreCase = true)
                    }
                    if (hasMobileAppParam) {
                        queryChanged = upsertQueryParam(queryPairs, "app", "desktop") || queryChanged
                    }
                }
                host.endsWith(".m.wikipedia.org") -> {
                    newHost = host.replace(".m.wikipedia.org", ".wikipedia.org")
                }
                host == "m.wikipedia.org" -> {
                    newHost = "wikipedia.org"
                }
                host == "m.facebook.com" || host == "mbasic.facebook.com" || host == "touch.facebook.com" -> {
                    newHost = "www.facebook.com"
                }
                host == "mobile.twitter.com" || host == "m.twitter.com" -> {
                    newHost = "twitter.com"
                }
                host == "mobile.x.com" || host == "m.x.com" -> {
                    newHost = "x.com"
                }
                host == "m.reddit.com" || host == "i.reddit.com" -> {
                    newHost = "www.reddit.com"
                }
                host == "m.imdb.com" -> {
                    newHost = "www.imdb.com"
                }
                host == "m.twitch.tv" -> {
                    newHost = "www.twitch.tv"
                }
                host.startsWith("mobile.") && host.removePrefix("mobile.").contains('.') -> {
                    newHost = host.removePrefix("mobile.")
                }
                host.startsWith("m.") -> {
                    val parent = host.removePrefix("m.")
                    if (parent in KNOWN_M_SUBDOMAIN_PARENTS) {
                        newHost = "www.$parent"
                    }
                }
            }
        } else {
            // Turning desktop mode OFF: strip explicit desktop-forcing query flags on YouTube
            if (host == "www.youtube.com" || host == "youtube.com" || host == "m.youtube.com") {
                val removed = queryPairs.removeAll { (k, v) ->
                    (k.equals("app", ignoreCase = true) && v.equals("desktop", ignoreCase = true)) ||
                        k.equals("persist_app", ignoreCase = true)
                }
                if (removed) queryChanged = true
            }
        }

        if (newHost == host && !queryChanged) {
            return trimmed
        }

        val rebuiltQuery = if (queryPairs.isEmpty()) {
            null
        } else {
            queryPairs.joinToString("&") { (k, v) -> if (v == null) k else "$k=$v" }
        }
        return runCatching {
            rebuildUriPreservingEncoding(
                scheme = uri.scheme,
                userInfo = uri.rawUserInfo,
                host = newHost,
                port = uri.port,
                rawPath = uri.rawPath,
                rawQuery = rebuiltQuery,
                rawFragment = uri.rawFragment
            )
        }.getOrDefault(trimmed)
    }

    fun isMobileSubdomainHost(host: String): Boolean {
        val h = host.lowercase(Locale.US).trim().trimEnd('.')
        if (h.isBlank() || h in NON_MOBILE_M_HOSTS) return false
        if (h.startsWith("m.") && h.removePrefix("m.") in KNOWN_M_SUBDOMAIN_PARENTS) return true
        return (h.startsWith("mobile.") && h.removePrefix("mobile.").contains('.')) ||
            h.endsWith(".m.wikipedia.org") ||
            h == "mbasic.facebook.com" ||
            h == "touch.facebook.com" ||
            h == "i.reddit.com"
    }

    fun isBlockedNavigationScheme(scheme: String?): Boolean {
        val s = scheme?.lowercase(Locale.US)?.trim().orEmpty()
        return s.isEmpty() || s in BLOCKED_NAVIGATION_SCHEMES
    }

    fun isBlockedSubresourceScheme(scheme: String?): Boolean {
        val s = scheme?.lowercase(Locale.US)?.trim().orEmpty()
        return s in BLOCKED_SUBRESOURCE_SCHEMES
    }

    fun isAllowedExternalAppScheme(scheme: String?): Boolean {
        val s = scheme?.lowercase(Locale.US)?.trim().orEmpty()
        return s in ALLOWED_EXTERNAL_SCHEMES
    }

    fun describeExternalScheme(scheme: String?): String {
        return when (scheme?.lowercase(Locale.US)?.trim().orEmpty()) {
            "tel" -> "Phone"
            "mailto" -> "Email"
            "sms", "smsto" -> "Messages"
            "geo" -> "Maps"
            "market" -> "App Store"
            "upi" -> "Payment app"
            "whatsapp" -> "WhatsApp"
            "tg" -> "Telegram"
            "intent" -> "Another app"
            "vscode", "vscode-insiders" -> "VS Code"
            "wc", "metamask", "phantom", "cbwallet", "trust", "rainbow",
            "rabby", "okx", "solflare", "backpack", "zerion", "uniswap", "bitkeep" -> "Wallet app"
            else -> "Another app"
        }
    }

    fun sanitizeExternalFallbackUrl(rawUrl: String?): String? {
        val trimmed = rawUrl?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val scheme = parsed.scheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "http" && scheme != "https") return null
        if (parsed.host.isNullOrBlank()) return null
        return trimmed
    }

    /**
     * Checks whether a resolved [InetAddress] points to loopback, link-local, RFC-1918 private,
     * CGNAT (100.64.0.0/10), 0.0.0.0/8, IPv6 ULA (fc00::/7), fe80::/10, multicast, or
     * IPv4-mapped IPv6 (::ffff:a.b.c.d) private ranges.
     */
    fun isPrivateOrLoopbackAddress(addr: InetAddress): Boolean {
        if (addr.isAnyLocalAddress ||
            addr.isLoopbackAddress ||
            addr.isLinkLocalAddress ||
            addr.isSiteLocalAddress ||
            addr.isMulticastAddress
        ) {
            return true
        }
        val bytes = addr.address
        if (bytes.size == 4) {
            return isPrivateIpv4Bytes(
                bytes[0].toInt() and 0xFF,
                bytes[1].toInt() and 0xFF
            )
        }
        if (bytes.size == 16) {
            val b0 = bytes[0].toInt() and 0xFF
            val b1 = bytes[1].toInt() and 0xFF
            // IPv6 ULA fc00::/7
            if ((b0 and 0xFE) == 0xFC) return true
            // IPv6 link-local fe80::/10 (fe80..febf)
            if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true
            // IPv4-mapped IPv6 ::ffff:a.b.c.d
            val isV4Mapped = (0 until 10).all { bytes[it].toInt() == 0 } &&
                (bytes[10].toInt() and 0xFF) == 0xFF &&
                (bytes[11].toInt() and 0xFF) == 0xFF
            if (isV4Mapped) {
                return isPrivateIpv4Bytes(
                    bytes[12].toInt() and 0xFF,
                    bytes[13].toInt() and 0xFF
                )
            }
            // All-zero / ::1 check in raw bytes
            val prefixZero = (0 until 15).all { bytes[it].toInt() == 0 }
            if (prefixZero && ((bytes[15].toInt() and 0xFF) == 0 || (bytes[15].toInt() and 0xFF) == 1)) {
                return true
            }
        }
        return false
    }

    private fun isPrivateIpv4Bytes(b0: Int, b1: Int): Boolean {
        // 0.0.0.0/8, 10.0.0.0/8, 100.64.0.0/10 (CGNAT), 127.0.0.0/8, 169.254.0.0/16,
        // 172.16.0.0/12, 192.168.0.0/16, 224.0.0.0/4+ (multicast/reserved)
        if (b0 == 0 || b0 == 10 || b0 == 127 || b0 >= 224) return true
        if (b0 == 100 && b1 in 64..127) return true
        if (b0 == 169 && b1 == 254) return true
        if (b0 == 172 && b1 in 16..31) return true
        if (b0 == 192 && b1 == 168) return true
        return false
    }

    /**
     * Parses textual IP literals (dotted IPv4, single-integer/hex/octal IPv4 like `2130706433`
     * or `0x7f000001`, and IPv6 / IPv4-mapped IPv6 like `::ffff:127.0.0.1` or `0:0:0:0:0:0:0:1`)
     * without performing network DNS queries.
     */
    fun isPrivateOrLoopbackHost(host: String?): Boolean {
        if (host.isNullOrBlank()) return false
        val h = host.lowercase(Locale.US).trim().removePrefix("[").removeSuffix("]").trimEnd('.')
        if (h.isBlank()) return false
        if (h == "localhost" ||
            h.endsWith(".local") ||
            h.endsWith(".localhost") ||
            h.endsWith(".internal") ||
            h.endsWith(".invalid") ||
            h == "0.0.0.0" ||
            h == "::1" ||
            h == "::"
        ) {
            return true
        }

        // Single-integer or hex/octal non-dotted IPv4 literal (e.g. 2130706433, 0x7f000001, 0177.0.0.1)
        val numericIpv4 = parseNonStandardIpv4Literal(h)
        if (numericIpv4 != null) {
            return isPrivateIpv4Bytes(numericIpv4[0], numericIpv4[1])
        }

        // Standard IPv4 or IPv6 literal (checked safely without triggering DNS lookup)
        val looksLikeIpv4 = h.all { it.isDigit() || it == '.' } && h.contains('.')
        val looksLikeIpv6 = h.contains(':')
        if (looksLikeIpv4 || looksLikeIpv6) {
            val addr = runCatching { InetAddress.getByName(h) }.getOrNull() ?: return true
            return isPrivateOrLoopbackAddress(addr)
        }
        return false
    }

    private fun parseNonStandardIpv4Literal(host: String): IntArray? {
        if (host.contains(':')) return null
        val parts = host.split('.')
        if (parts.isEmpty() || parts.size > 4) return null
        // All parts must be valid decimal/hex/octal integer tokens
        val values = LongArray(parts.size)
        for (i in parts.indices) {
            val part = parts[i]
            if (part.isEmpty()) return null
            val parsed = when {
                part.startsWith("0x") -> part.substring(2).toLongOrNull(16)
                part.length > 1 && part.startsWith("0") -> part.toLongOrNull(8)
                else -> part.toLongOrNull(10)
            } ?: return null
            if (parsed < 0L) return null
            values[i] = parsed
        }
        val ip32: Long = when (values.size) {
            1 -> {
                if (values[0] > 0xFFFFFFFFL) return null
                values[0]
            }
            2 -> {
                if (values[0] > 0xFFL || values[1] > 0xFFFFFFL) return null
                (values[0] shl 24) or values[1]
            }
            3 -> {
                if (values[0] > 0xFFL || values[1] > 0xFFL || values[2] > 0xFFFFL) return null
                (values[0] shl 24) or (values[1] shl 16) or values[2]
            }
            4 -> {
                if (values.any { it > 0xFFL }) return null
                (values[0] shl 24) or (values[1] shl 16) or (values[2] shl 8) or values[3]
            }
            else -> return null
        }
        return intArrayOf(
            ((ip32 ushr 24) and 0xFFL).toInt(),
            ((ip32 ushr 16) and 0xFFL).toInt(),
            ((ip32 ushr 8) and 0xFFL).toInt(),
            (ip32 and 0xFFL).toInt()
        )
    }

    fun upgradeToHttpsIfEligible(rawUrl: String, httpsOnlyMode: Boolean): String {
        if (!httpsOnlyMode) return rawUrl
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true)) return trimmed
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return trimmed
        val host = uri.host ?: return trimmed
        if (isPrivateOrLoopbackHost(host)) return trimmed
        return "https://" + trimmed.substring("http://".length)
    }

    /**
     * Returns the plaintext `http://` counterpart for an `https://` URL when the user explicitly
     * opts to bypass HTTPS-First for a single host in the current session. Returns null for
     * non-HTTPS or malformed URLs.
     */
    fun buildHttpFallbackUrl(rawUrl: String): String? {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val host = uri.host?.takeIf { it.isNotBlank() } ?: return null
        if (host.contains('@')) return null
        return "http://" + trimmed.substring("https://".length)
    }

    /**
     * Returns true when a WebView main-frame error should be ignored rather than displayed
     * as a blocking error screen or counted as a `site_load_error` analytics event.
     * Filters out cancelled navigations (`ERR_ABORTED`), external app schemes, and stale errors
     * for URLs the tab has already navigated away from.
     */
    fun shouldIgnoreMainFrameLoadError(
        errorCode: Int,
        description: String,
        failingUrl: String,
        activeUrl: String
    ): Boolean {
        val upperDesc = description.uppercase(Locale.US)
        if (upperDesc.contains("ERR_ABORTED")) return true
        // ERROR_UNSUPPORTED_SCHEME (-10): handled by external app / intent navigation flow
        if (errorCode == -10 || upperDesc.contains("ERR_UNKNOWN_URL_SCHEME") || upperDesc.contains("UNSUPPORTED_SCHEME")) {
            return true
        }
        val cleanFailing = failingUrl.trim()
        val cleanActive = activeUrl.trim()
        if (cleanFailing.startsWith("http", ignoreCase = true) &&
            cleanActive.startsWith("http", ignoreCase = true)
        ) {
            val failingHost = extractNormalizedHost(cleanFailing)
            val activeHost = extractNormalizedHost(cleanActive)
            if (failingHost.isNotEmpty() && activeHost.isNotEmpty() && failingHost != activeHost) {
                return true
            }
        }
        return false
    }

    /**
     * Returns true for network/TLS/redirect-loop errors where a URL that Fevro itself
     * auto-upgraded from `http://` to `https://` should silently fall back to `http://` once.
     * Never triggers on DNS lookup failures or offline states.
     */
    fun isAutoHttpFallbackError(errorCode: Int, description: String): Boolean {
        val upperDesc = description.uppercase(Locale.US)
        if (upperDesc.contains("ERR_INTERNET_DISCONNECTED") ||
            upperDesc.contains("ERR_NETWORK_CHANGED") ||
            upperDesc.contains("ERR_ADDRESS_UNREACHABLE") ||
            upperDesc.contains("ERR_NAME_NOT_RESOLVED")
        ) {
            return false
        }
        // WebViewClient constants: ERROR_CONNECT (-6), ERROR_TIMEOUT (-8),
        // ERROR_REDIRECT_LOOP (-9), ERROR_FAILED_SSL_HANDSHAKE (-11)
        if (errorCode == -6 || errorCode == -8 || errorCode == -9 || errorCode == -11) {
            return true
        }
        return upperDesc.contains("ERR_CONNECTION_REFUSED") ||
            upperDesc.contains("ERR_CONNECTION_RESET") ||
            upperDesc.contains("ERR_CONNECTION_CLOSED") ||
            upperDesc.contains("ERR_CONNECTION_TIMED_OUT") ||
            upperDesc.contains("ERR_TIMED_OUT") ||
            upperDesc.contains("ERR_SSL_") ||
            upperDesc.contains("ERR_CERT_") ||
            upperDesc.contains("ERR_TOO_MANY_REDIRECTS")
    }

    private fun extractNormalizedHost(rawUrl: String): String {
        return runCatching { URI(rawUrl).host }
            .getOrNull()
            ?.trim()
            ?.lowercase(Locale.US)
            ?.removePrefix("www.")
            ?.trimEnd('.')
            .orEmpty()
    }

    /**
     * Prevents session cookies or auth headers from leaking when an HTTP download redirects
     * across different hosts or downgrades from HTTPS to HTTP.
     */
    fun shouldStripSensitiveHeadersOnRedirect(
        originalHost: String?,
        targetHost: String?,
        originalScheme: String? = null,
        targetScheme: String? = null
    ): Boolean {
        val orig = originalHost?.lowercase(Locale.US)?.trim()?.trimEnd('.').orEmpty()
        val target = targetHost?.lowercase(Locale.US)?.trim()?.trimEnd('.').orEmpty()
        if (orig.isEmpty() || target.isEmpty()) return true
        if (orig != target) return true
        if (originalScheme.equals("https", ignoreCase = true) && !targetScheme.equals("https", ignoreCase = true)) {
            return true
        }
        return false
    }

    /**
     * Blocks public downloads from redirecting into private/loopback LAN services,
     * non-HTTP(S) schemes, or downgrading from HTTPS to plaintext HTTP on public hosts.
     */
    fun isUnsafeRedirectTarget(
        originalHost: String?,
        targetScheme: String?,
        targetHost: String?,
        originalScheme: String? = null
    ): Boolean {
        val scheme = targetScheme?.lowercase(Locale.US).orEmpty()
        if (scheme != "http" && scheme != "https") return true
        if (!isPrivateOrLoopbackHost(originalHost) && isPrivateOrLoopbackHost(targetHost)) {
            return true
        }
        if (originalScheme.equals("https", ignoreCase = true) &&
            scheme == "http" &&
            !isPrivateOrLoopbackHost(targetHost)
        ) {
            return true
        }
        return false
    }

    /**
     * Unconditionally prepends a strict Content-Security-Policy meta tag at the very start of
     * locally opened HTML files (never relying on a `<head>` regex that HTML comments like
     * `<!-- <head> -->` could trick) so untrusted files cannot execute scripts or make network requests.
     */
    fun wrapLocalHtmlWithCsp(html: String): String {
        val clean = html.removePrefix("\uFEFF")
        val doctypeMatch = LEADING_DOCTYPE_REGEX.find(clean)
        if (doctypeMatch != null) {
            val end = doctypeMatch.range.last + 1
            return buildString(clean.length + LOCAL_HTML_CSP_META.length + 4) {
                append(clean, 0, end)
                append('\n')
                append(LOCAL_HTML_CSP_META)
                append('\n')
                append(clean, end, clean.length)
            }
        }
        return "<!DOCTYPE html>\n$LOCAL_HTML_CSP_META\n$clean"
    }

    fun isDangerousExecutableDownload(fileName: String, mimeType: String?): Boolean {
        val lowerName = fileName.trim().lowercase(Locale.US)
        val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        if (cleanMime in DANGEROUS_DOWNLOAD_MIMES) return true
        return DANGEROUS_DOWNLOAD_EXTENSIONS.any { lowerName.endsWith(it) }
    }

    /**
     * Validates external ACTION_VIEW local HTML URIs before opening via ContentResolver:
     * - Requires content:// (rejects file:// URIs on API 24+ to prevent reading app-private files).
     * - Rejects empty authorities and any authority belonging to this app's own FileProvider/package.
     * - Requires resolved MIME type to be text/html or application/xhtml+xml.
     */
    fun isAllowedLocalHtmlIntentUri(
        scheme: String?,
        authority: String?,
        appPackageName: String,
        mimeType: String?
    ): Boolean {
        val normScheme = scheme?.trim()?.lowercase(Locale.US).orEmpty()
        if (normScheme != "content") return false

        val normAuthority = authority?.trim()?.lowercase(Locale.US).orEmpty()
        if (normAuthority.isEmpty()) return false

        val normPkg = appPackageName.trim().lowercase(Locale.US)
        if (normPkg.isNotEmpty() && (
                normAuthority == normPkg ||
                    normAuthority == "$normPkg.fileprovider" ||
                    normAuthority.startsWith("$normPkg.")
                )
        ) {
            return false
        }

        val cleanMime = mimeType?.substringBefore(';')?.trim()?.lowercase(Locale.US).orEmpty()
        return cleanMime in ALLOWED_LOCAL_HTML_MIMES
    }

    /**
     * Filters WebView PermissionRequest.resources down to ONLY the specific resource types
     * explicitly approved for this origin (never granting unrequested or unapproved capabilities).
     * Protected media (EME/DRM) is only granted on secure https:// origins.
     */
    fun filterApprovedWebPermissions(
        requestedResources: Array<String>,
        cameraAllowed: Boolean,
        micAllowed: Boolean,
        isHttpsOrigin: Boolean
    ): Array<String> {
        if (!isHttpsOrigin) return emptyArray()
        val approved = ArrayList<String>(requestedResources.size)
        for (resource in requestedResources) {
            when (resource) {
                RESOURCE_VIDEO_CAPTURE -> if (cameraAllowed) approved.add(resource)
                RESOURCE_AUDIO_CAPTURE -> if (micAllowed) approved.add(resource)
                RESOURCE_PROTECTED_MEDIA_ID -> approved.add(resource)
            }
        }
        return approved.distinct().toTypedArray()
    }

    /**
     * Requires a secure HTTPS origin for WebView geolocation requests so cleartext HTTP pages
     * (or MITM-injected pages matching a previously allowed HTTPS hostname) can never access GPS.
     */
    fun isAllowedGeolocationOrigin(origin: String?): Boolean {
        val raw = origin?.trim().orEmpty()
        if (!raw.startsWith("https://", ignoreCase = true)) return false
        val host = runCatching { URI(raw).host }.getOrNull().orEmpty().trim()
        return host.isNotEmpty()
    }

    /**
     * Validates an incoming WebView HTTP Basic Auth challenge:
     * - Refuses cleartext HTTP Basic Auth on public networks (requires HTTPS top-level page or local LAN).
     * - Refuses cross-origin third-party subresource auth prompts (e.g., hidden 401 image/iframe
     *   trying to spoof a login dialog over an unrelated website).
     */
    fun isAllowedHttpAuthChallenge(topLevelUrl: String?, authHost: String?): Boolean {
        val cleanUrl = topLevelUrl?.trim().orEmpty()
        val cleanAuthHost = authHost?.trim()?.lowercase(Locale.ROOT)?.removePrefix("www.")?.trimEnd('.').orEmpty()
        if (cleanUrl.isEmpty() || cleanAuthHost.isEmpty()) return false
        val isHttps = cleanUrl.startsWith("https://", ignoreCase = true)
        val isLocalLan = isPrivateOrLoopbackHost(cleanAuthHost)
        if (!isHttps && !isLocalLan) return false

        val topHost = runCatching { URI(cleanUrl).host }
            .getOrNull()
            ?.trim()
            ?.lowercase(Locale.ROOT)
            ?.removePrefix("www.")
            ?.trimEnd('.')
            .orEmpty()
        if (topHost.isEmpty()) return false

        return cleanAuthHost == topHost ||
            cleanAuthHost.endsWith(".$topHost") ||
            topHost.endsWith(".$cleanAuthHost")
    }

    private fun parseQueryPairs(rawQuery: String?): List<Pair<String, String?>> {
        if (rawQuery.isNullOrEmpty()) return emptyList()
        return rawQuery.split('&').filter { it.isNotEmpty() }.map { part ->
            val eq = part.indexOf('=')
            if (eq == -1) part to null else part.substring(0, eq) to part.substring(eq + 1)
        }
    }

    private fun upsertQueryParam(
        pairs: MutableList<Pair<String, String?>>,
        key: String,
        value: String
    ): Boolean {
        var found = false
        var changed = false
        val iter = pairs.listIterator()
        while (iter.hasNext()) {
            val (k, v) = iter.next()
            if (k.equals(key, ignoreCase = true)) {
                if (!found) {
                    found = true
                    if (v != value) {
                        iter.set(key to value)
                        changed = true
                    }
                } else {
                    iter.remove()
                    changed = true
                }
            }
        }
        if (!found) {
            pairs.add(key to value)
            changed = true
        }
        return changed
    }

    private fun rebuildUriPreservingEncoding(
        scheme: String,
        userInfo: String?,
        host: String,
        port: Int,
        rawPath: String?,
        rawQuery: String?,
        rawFragment: String?
    ): String {
        return buildString {
            append(scheme).append("://")
            if (!userInfo.isNullOrEmpty()) {
                append(userInfo).append('@')
            }
            append(host)
            if (port != -1) {
                append(':').append(port)
            }
            if (!rawPath.isNullOrEmpty()) {
                append(rawPath)
            }
            if (!rawQuery.isNullOrEmpty()) {
                append('?').append(rawQuery)
            }
            if (!rawFragment.isNullOrEmpty()) {
                append('#').append(rawFragment)
            }
        }
    }
}
