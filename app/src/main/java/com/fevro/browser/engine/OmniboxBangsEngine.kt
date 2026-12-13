package com.fevro.browser.engine

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

data class SearchBang(
    val trigger: String,
    val name: String,
    val shortLabel: String,
    val urlTemplate: String,
    val homeUrl: String
) {
    fun buildUrl(query: String): String {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return homeUrl
        val encoded = URLEncoder.encode(trimmed, StandardCharsets.UTF_8.name())
            .replace("+", "%20")
        return urlTemplate.replace("{query}", encoded)
    }
}

data class BangMatch(
    val bang: SearchBang,
    val cleanQuery: String,
    val resolvedUrl: String
)

/**
 * Pure-Kotlin Omnibox Quick Search Bangs engine (!g, !ddg, !w, !gh, !yt, !rd, !mdn, etc.).
 * Supports both leading bangs ("!gh jetpack compose") and trailing bangs ("jetpack compose !gh").
 */
object OmniboxBangsEngine {

    val builtInBangs: List<SearchBang> = listOf(
        SearchBang("bd", "百度", "百度", "https://m.baidu.com/s?word={query}", "https://m.baidu.com"),
        SearchBang("bi", "必应中国", "必应", "https://cn.bing.com/search?q={query}", "https://cn.bing.com"),
        SearchBang("bl", "哔哩哔哩", "B站", "https://m.bilibili.com/search?keyword={query}", "https://m.bilibili.com"),
        SearchBang("zh", "知乎", "知乎", "https://www.zhihu.com/search?q={query}", "https://www.zhihu.com"),
        SearchBang("g", "Google", "Google", "https://www.google.com/search?q={query}", "https://www.google.com"),
        SearchBang("ddg", "DuckDuckGo", "DDG", "https://duckduckgo.com/?q={query}", "https://duckduckgo.com"),
        SearchBang("br", "Brave Search", "Brave", "https://search.brave.com/search?q={query}", "https://search.brave.com"),
        SearchBang("b", "Bing", "Bing", "https://www.bing.com/search?q={query}", "https://www.bing.com"),
        SearchBang("w", "Wikipedia", "Wiki", "https://en.wikipedia.org/w/index.php?search={query}", "https://en.wikipedia.org"),
        SearchBang("gh", "GitHub", "GitHub", "https://github.com/search?q={query}", "https://github.com"),
        SearchBang("yt", "YouTube", "YouTube", "https://www.youtube.com/results?search_query={query}", "https://www.youtube.com"),
        SearchBang("rd", "Reddit", "Reddit", "https://www.reddit.com/search/?q={query}", "https://www.reddit.com"),
        SearchBang("so", "Stack Overflow", "SO", "https://stackoverflow.com/search?q={query}", "https://stackoverflow.com"),
        SearchBang("mdn", "MDN Web Docs", "MDN", "https://developer.mozilla.org/en-US/search?q={query}", "https://developer.mozilla.org"),
        SearchBang("npm", "npm Registry", "npm", "https://www.npmjs.com/search?q={query}", "https://www.npmjs.com"),
        SearchBang("maps", "Google Maps", "Maps", "https://www.google.com/maps/search/{query}", "https://www.google.com/maps"),
        SearchBang("tr", "Google Translate", "Translate", "https://translate.google.com/?sl=auto&tl=en&text={query}", "https://translate.google.com"),
        SearchBang("kt", "Kotlin Docs", "Kotlin", "https://kotlinlang.org/docs/home.html?q={query}", "https://kotlinlang.org/docs/home.html")
    )

    private val cnTranslateBang = SearchBang(
        "tr",
        "必应翻译",
        "翻译",
        "https://cn.bing.com/translator/?text={query}",
        "https://cn.bing.com/translator"
    )

    private val baseBangMap: Map<String, SearchBang> = builtInBangs.associateBy { it.trigger }

    private fun lookupBang(trigger: String): SearchBang? {
        if (trigger == "tr" && com.fevro.browser.data.RegionDetector.isChinaMainland) {
            return cnTranslateBang
        }
        return baseBangMap[trigger]
    }

    /**
     * Parses a user omnibox query for a valid search bang.
     * Returns null if no bang token is present or if the input is a URL.
     */
    fun parseBangQuery(rawInput: String): BangMatch? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty() || !trimmed.contains('!')) return null
        if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) return null

        // Leading bang: "!gh compose" or "!w"
        if (trimmed.startsWith("!")) {
            val spaceIdx = trimmed.indexOfFirst { it.isWhitespace() }
            val trigger = if (spaceIdx == -1) {
                trimmed.substring(1).lowercase()
            } else {
                trimmed.substring(1, spaceIdx).lowercase()
            }
            val bang = lookupBang(trigger) ?: return null
            val query = if (spaceIdx == -1) "" else trimmed.substring(spaceIdx + 1).trim()
            return BangMatch(
                bang = bang,
                cleanQuery = query,
                resolvedUrl = bang.buildUrl(query)
            )
        }

        // Trailing bang: "compose !gh"
        val lastSpace = trimmed.indexOfLast { it.isWhitespace() }
        if (lastSpace > 0 && lastSpace + 1 < trimmed.length && trimmed[lastSpace + 1] == '!') {
            val trigger = trimmed.substring(lastSpace + 2).lowercase()
            val bang = lookupBang(trigger) ?: return null
            val query = trimmed.substring(0, lastSpace).trim()
            return BangMatch(
                bang = bang,
                cleanQuery = query,
                resolvedUrl = bang.buildUrl(query)
            )
        }

        return null
    }

    /**
     * Returns matching bangs for inline discovery when the user starts typing "!".
     */
    fun suggestBangs(rawInput: String, limit: Int = 6): List<SearchBang> {
        val trimmed = rawInput.trim()
        if (!trimmed.startsWith("!") || trimmed.contains(' ')) return emptyList()
        val prefix = trimmed.substring(1).lowercase()
        if (prefix.isEmpty()) return builtInBangs.take(limit)
        return builtInBangs.filter {
            it.trigger.startsWith(prefix) || it.name.contains(prefix, ignoreCase = true)
        }.take(limit)
    }
}
