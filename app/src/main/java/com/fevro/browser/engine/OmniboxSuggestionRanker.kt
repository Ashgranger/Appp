package com.fevro.browser.engine

import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.HistoryEntity
import com.fevro.browser.data.SearchQueryHistoryEntity
import com.fevro.browser.viewmodel.OmniboxSuggestion
import com.fevro.browser.viewmodel.SuggestionKind
import com.fevro.browser.viewmodel.TabSession

data class RankedOmniboxResult(
    val suggestions: List<OmniboxSuggestion>,
    val inlineCompletion: String?
)

/**
 * Pure, deterministic unified suggestion ranker for Fevro's Smart Address Bar.
 * Merges and ranks open tabs, bookmarks, browsing history, recent searches, and
 * remote search suggestions while deduplicating URLs and computing inline domain completion.
 */
object OmniboxSuggestionRanker {

    fun rank(
        rawQuery: String,
        openTabs: List<TabSession>,
        activeTabId: String,
        bookmarks: List<BookmarkEntity>,
        history: List<HistoryEntity>,
        mostSearched: List<SearchQueryHistoryEntity>,
        remoteSuggestions: List<String>,
        searchEngineName: String,
        nowMillis: Long = System.currentTimeMillis(),
        maxResults: Int = 14
    ): RankedOmniboxResult {
        val query = rawQuery.trim()
        val q = query.lowercase()

        if (q.isEmpty()) {
            val initial = mutableListOf<OmniboxSuggestion>()
            val seenUrls = HashSet<String>()
            mostSearched.take(4).forEach { sq ->
                initial.add(
                    OmniboxSuggestion(
                        title = sq.query,
                        url = sq.query,
                        kind = SuggestionKind.MOST_SEARCHED,
                        engineName = searchEngineName,
                        score = 100 + minOf(sq.searchCount * 4, 30)
                    )
                )
            }
            bookmarks.take(4).forEach { bm ->
                val norm = normalizeUrlKey(bm.url)
                if (seenUrls.add(norm)) {
                    initial.add(
                        OmniboxSuggestion(
                            title = bm.title.ifBlank { extractHost(bm.url) },
                            url = bm.url,
                            kind = SuggestionKind.BOOKMARK,
                            score = 80
                        )
                    )
                }
            }
            history.take(4).forEach { h ->
                val norm = normalizeUrlKey(h.url)
                if (seenUrls.add(norm)) {
                    initial.add(
                        OmniboxSuggestion(
                            title = h.title.ifBlank { extractHost(h.url) },
                            url = h.url,
                            kind = SuggestionKind.HISTORY,
                            score = 60
                        )
                    )
                }
            }
            return RankedOmniboxResult(
                suggestions = initial.take(maxResults),
                inlineCompletion = null
            )
        }

        val candidates = mutableListOf<OmniboxSuggestion>()
        val seenUrlKeys = HashSet<String>()
        val seenSearchKeys = HashSet<String>()

        // 1. Open Tabs (highest priority for instant tab switching)
        openTabs
            .asSequence()
            .filter { !it.isStartPage && !it.isArchived && it.id != activeTabId }
            .forEach { tab ->
                val score = scoreUrlCandidate(
                    queryLower = q,
                    title = tab.title,
                    url = tab.url,
                    baseBonus = 50
                )
                if (score > 0) {
                    val key = normalizeUrlKey(tab.url)
                    if (seenUrlKeys.add(key)) {
                        candidates.add(
                            OmniboxSuggestion(
                                title = tab.title.ifBlank { tab.displayHost },
                                url = tab.url,
                                kind = SuggestionKind.OPEN_TAB,
                                tabId = tab.id,
                                score = score
                            )
                        )
                    }
                }
            }

        // 2. Bookmarks
        bookmarks.forEach { bm ->
            val score = scoreUrlCandidate(
                queryLower = q,
                title = bm.title,
                url = bm.url,
                baseBonus = if (bm.isSpeedDial) 38 else 30
            )
            if (score > 0) {
                val key = normalizeUrlKey(bm.url)
                if (seenUrlKeys.add(key)) {
                    candidates.add(
                        OmniboxSuggestion(
                            title = bm.title.ifBlank { extractHost(bm.url) },
                            url = bm.url,
                            kind = SuggestionKind.BOOKMARK,
                            score = score
                        )
                    )
                }
            }
        }

        // 3. History (with recency boost)
        val dayMs = 24L * 60L * 60L * 1000L
        history.forEach { h ->
            val ageMs = (nowMillis - h.visitedAt).coerceAtLeast(0L)
            val recencyBonus = when {
                ageMs <= dayMs -> 22
                ageMs <= 7L * dayMs -> 12
                else -> 4
            }
            val score = scoreUrlCandidate(
                queryLower = q,
                title = h.title,
                url = h.url,
                baseBonus = recencyBonus
            )
            if (score > 0) {
                val key = normalizeUrlKey(h.url)
                if (seenUrlKeys.add(key)) {
                    candidates.add(
                        OmniboxSuggestion(
                            title = h.title.ifBlank { extractHost(h.url) },
                            url = h.url,
                            kind = SuggestionKind.HISTORY,
                            score = score
                        )
                    )
                }
            }
        }

        // 4. Frequent Local Searches
        mostSearched.forEach { sq ->
            val lower = sq.query.lowercase()
            val matchScore = when {
                lower == q -> 115
                lower.startsWith(q) -> 95
                lower.contains(q) -> 55
                else -> 0
            }
            if (matchScore > 0 && seenSearchKeys.add(lower)) {
                candidates.add(
                    OmniboxSuggestion(
                        title = sq.query,
                        url = sq.query,
                        kind = SuggestionKind.MOST_SEARCHED,
                        engineName = searchEngineName,
                        score = matchScore + minOf(sq.searchCount * 3, 24)
                    )
                )
            }
        }

        // 5. Remote Search Suggestions
        remoteSuggestions.forEachIndexed { idx, suggestion ->
            val trimmed = suggestion.trim()
            val lower = trimmed.lowercase()
            if (trimmed.isNotBlank() && seenSearchKeys.add(lower)) {
                val prefixBoost = if (lower.startsWith(q)) 20 else 0
                candidates.add(
                    OmniboxSuggestion(
                        title = trimmed,
                        url = trimmed,
                        kind = SuggestionKind.WEB_SEARCH,
                        engineName = searchEngineName,
                        score = 48 + prefixBoost - (idx * 3)
                    )
                )
            }
        }

        val sorted = candidates
            .sortedByDescending { it.score }
            .take(maxResults)

        // Compute inline domain autocomplete (only when query has no whitespace & >= 2 chars)
        val inlineCompletion = if (!q.contains(' ') && q.length >= 2) {
            val cleanPrefix = q.removePrefix("https://").removePrefix("http://").removePrefix("www.")
            sorted
                .asSequence()
                .filter { it.kind == SuggestionKind.BOOKMARK || it.kind == SuggestionKind.HISTORY || it.kind == SuggestionKind.OPEN_TAB }
                .map { extractHost(it.url) }
                .firstOrNull { host ->
                    host.isNotBlank() && host.startsWith(cleanPrefix, ignoreCase = true) && host.length > cleanPrefix.length
                }
        } else {
            null
        }

        return RankedOmniboxResult(
            suggestions = sorted,
            inlineCompletion = inlineCompletion
        )
    }

    fun looksLikeUrl(raw: String): Boolean {
        val text = raw.trim()
        if (text.isEmpty() || text.contains(' ') || text.contains('\n')) return false
        if (text.startsWith("http://", ignoreCase = true) || text.startsWith("https://", ignoreCase = true)) {
            return true
        }
        val dotIndex = text.indexOf('.')
        return dotIndex > 0 && dotIndex < text.length - 1 && !text.startsWith(".") && !text.endsWith(".")
    }

    private fun scoreUrlCandidate(
        queryLower: String,
        title: String,
        url: String,
        baseBonus: Int
    ): Int {
        val host = extractHost(url).lowercase()
        val titleLower = title.lowercase()
        val urlLower = url.lowercase()

        val matchScore = when {
            host == queryLower -> 150
            host.startsWith(queryLower) -> 125
            titleLower.startsWith(queryLower) -> 100
            host.contains(queryLower) -> 80
            titleLower.contains(queryLower) -> 60
            urlLower.contains(queryLower) -> 42
            else -> 0
        }
        return if (matchScore > 0) matchScore + baseBonus else 0
    }

    internal fun extractHost(url: String): String {
        val trimmed = url.trim()
        val withoutScheme = trimmed
            .removePrefix("https://")
            .removePrefix("http://")
        val hostPart = withoutScheme
            .substringBefore('/')
            .substringBefore('?')
            .substringBefore('#')
            .substringBefore(':')
        return hostPart.removePrefix("www.").lowercase()
    }

    internal fun normalizeUrlKey(url: String): String {
        return url.trim()
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .trimEnd('/')
    }
}
