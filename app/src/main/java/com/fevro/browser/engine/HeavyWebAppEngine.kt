package com.fevro.browser.engine

import java.util.Locale

/**
 * Classifies and configures runtime handling for heavy real-time web applications
 * such as prediction markets (Polymarket, Kalshi), perpetual DEX trading terminals
 * (Hyperliquid, dYdX, GMX, Drift, Jupiter, Vertex, Aevo, Lighter, Paradex),
 * interactive charting suites (TradingView, DexScreener), and cloud IDEs / workspaces
 * (GitHub Codespaces, VS Code Web, Replit, StackBlitz, Figma).
 *
 * Heavy web apps rely on high-frequency WebSockets, WebAssembly, WebGL/Canvas rendering,
 * IndexedDB/Service Workers, cross-origin OAuth/wallet signers, and internal scrollable
 * viewports that are severely degraded by generic DOM observers, forced overflow overrides,
 * third-party cookie blocking, or pull-to-refresh gesture hijacking.
 */
object HeavyWebAppEngine {

    private val PREDICTION_MARKET_DOMAINS = setOf(
        "polymarket.com",
        "kalshi.com",
        "metaculus.com",
        "manifold.markets",
        "omen.eth.limo",
        "azuro.org",
        "limitless.exchange"
    )

    private val PERP_DEX_AND_TRADING_DOMAINS = setOf(
        "hyperliquid.xyz",
        "dydx.exchange",
        "dydx.trade",
        "gmx.io",
        "drift.trade",
        "jup.ag",
        "vertexprotocol.com",
        "aevo.xyz",
        "lighter.xyz",
        "paradex.trade",
        "kwenta.io",
        "orderly.network",
        "raydium.io",
        "gains.trade",
        "mux.network",
        "bluefin.io",
        "ostium.app",
        "rabbitx.io",
        "synthetix.io",
        "asterdex.com",
        "pacifica.fi",
        "edgex.exchange",
        "extended.exchange",
        "backpack.exchange",
        "avantis.fi",
        "intentx.io",
        "kiloex.io",
        "woofi.org",
        "perennial.finance",
        "vest.exchange",
        "grvt.io",
        "hibachi.xyz",
        "tradingview.com",
        "dexscreener.com",
        "birdeye.so",
        "coinglass.com",
        "uniswap.org",
        "aave.com",
        "1inch.io",
        "defillama.com",
        "binance.com",
        "binance.us",
        "bybit.com",
        "okx.com",
        "coinbase.com",
        "kraken.com",
        "kucoin.com",
        "bitget.com",
        "gate.io"
    )

    private val CLOUD_IDE_AND_WORKSPACE_DOMAINS = setOf(
        "github.dev",
        "vscode.dev",
        "codespaces.new",
        "gitpod.io",
        "idx.google.com",
        "replit.com",
        "stackblitz.com",
        "stackblitz.io",
        "codesandbox.io",
        "csb.app",
        "figma.com",
        "excalidraw.com",
        "photopea.com",
        "colab.research.google.com",
        "linear.app",
        "notion.so",
        "miro.com",
        "tldraw.com",
        "canva.com"
    )

    private val ALL_HEAVY_DOMAINS: Set<String> =
        PREDICTION_MARKET_DOMAINS + PERP_DEX_AND_TRADING_DOMAINS + CLOUD_IDE_AND_WORKSPACE_DOMAINS

    private val TRADING_SUBDOMAIN_PREFIXES = setOf(
        "trade",
        "perp",
        "perps",
        "dex",
        "pro",
        "exchange",
        "futures",
        "terminal"
    )

    private val TRADING_HOST_HINTS = listOf(
        "exchange",
        "perp",
        "dex",
        "swap",
        "trade",
        "market",
        "finance",
        "protocol"
    )

    fun isHeavyWebApp(host: String?, url: String = ""): Boolean {
        val norm = normalizeHost(host, url)
        if (norm.isBlank()) return false

        if (matchesAnyDomain(norm, ALL_HEAVY_DOMAINS)) return true
        if (isGitHubCodespacesUrl(norm, url)) return true
        if (norm.endsWith(".app.github.dev") || norm.endsWith(".github.dev") || norm.endsWith(".gitpod.io")) {
            return true
        }

        // Heuristic match for emerging perp DEXs and trading terminals (e.g. trade.foo.xyz, perps.bar.io)
        val firstLabel = norm.substringBefore('.')
        if (firstLabel in TRADING_SUBDOMAIN_PREFIXES && norm.count { it == '.' } >= 2) {
            return true
        }
        val pathLower = url.lowercase(Locale.ROOT)
        if (TRADING_HOST_HINTS.any { norm.contains(it) } &&
            (pathLower.contains("/trade") || pathLower.contains("/perp") || pathLower.contains("/market") || pathLower.contains("/futures"))
        ) {
            return true
        }
        return false
    }

    /**
     * Full-viewport interactive workspaces and trading terminals (Codespaces, VS Code Web,
     * Perp DEXs, TradingView, Figma) own their own internal scroll containers and canvas drags.
     * Disabling browser-level pull-to-refresh and edge-swipe prevents accidental page reloads
     * while scrolling code, terminals, orderbooks, or panning charts.
     */
    fun isInteractiveWorkspaceOrChartApp(host: String?, url: String = ""): Boolean {
        val norm = normalizeHost(host, url)
        if (norm.isBlank()) return false
        if (isGitHubCodespacesUrl(norm, url)) return true
        if (matchesAnyDomain(norm, CLOUD_IDE_AND_WORKSPACE_DOMAINS)) return true
        if (matchesAnyDomain(norm, PERP_DEX_AND_TRADING_DOMAINS)) return true
        val firstLabel = norm.substringBefore('.')
        if (firstLabel in TRADING_SUBDOMAIN_PREFIXES && norm.count { it == '.' } >= 2) {
            return true
        }
        return false
    }

    /**
     * Heavy web apps that rely on cross-origin auth/signer/extension iframes (GitHub Codespaces
     * <-> github.com <-> vscode-cdn.net, Polymarket Magic/Privy/Turnstile, DEX embedded wallets).
     */
    fun needsCrossOriginAuthCookies(host: String?, url: String = ""): Boolean {
        val norm = normalizeHost(host, url)
        if (norm.isBlank()) return false
        if (norm == "github.com" || norm.endsWith(".github.com") || norm.endsWith(".github.dev")) {
            return true
        }
        return isHeavyWebApp(norm, url)
    }

    fun getCategoryLabel(host: String?, url: String = ""): String? {
        val norm = normalizeHost(host, url)
        if (norm.isBlank()) return null
        return when {
            isGitHubCodespacesUrl(norm, url) || matchesAnyDomain(norm, CLOUD_IDE_AND_WORKSPACE_DOMAINS) -> "Cloud IDE & Workspace"
            matchesAnyDomain(norm, PREDICTION_MARKET_DOMAINS) -> "Prediction Market"
            matchesAnyDomain(norm, PERP_DEX_AND_TRADING_DOMAINS) -> "Perp DEX & Trading"
            isHeavyWebApp(norm, url) -> "Heavy Web App"
            else -> null
        }
    }

    private fun isGitHubCodespacesUrl(normHost: String, url: String): Boolean {
        if (normHost == "github.dev" || normHost.endsWith(".github.dev") || normHost == "codespaces.new") {
            return true
        }
        if (normHost == "github.com") {
            val lower = url.lowercase(Locale.ROOT)
            if (lower.contains("/codespaces") || lower.contains("codespace")) {
                return true
            }
        }
        return false
    }

    private fun normalizeHost(host: String?, url: String): String {
        val raw = if (!host.isNullOrBlank()) host else url
        return SwiftShieldEngine.normalizeHost(raw)
    }

    private fun matchesAnyDomain(host: String, domains: Set<String>): Boolean {
        if (host in domains) return true
        var dot = host.indexOf('.')
        while (dot != -1 && dot + 1 < host.length) {
            if (host.substring(dot + 1) in domains) return true
            dot = host.indexOf('.', dot + 1)
        }
        return false
    }
}
