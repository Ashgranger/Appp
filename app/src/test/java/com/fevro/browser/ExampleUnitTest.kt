package com.fevro.browser

import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.ThemeMode
import com.fevro.browser.data.ToolbarShortcutAction
import com.fevro.browser.engine.NewsCategory
import com.fevro.browser.engine.NewsFeedService
import com.fevro.browser.engine.SearchSuggestionService
import com.fevro.browser.engine.SwiftShieldEngine
import org.junit.Assert.*
import org.junit.Test

/**
 * Local JVM unit tests for browser preferences, OpenSearch suggestions, and live RSS news parsing.
 */
class ExampleUnitTest {
  @Test
  fun addition_isCorrect() {
    assertEquals(4, 2 + 2)
  }

  @Test
  fun defaultPreferences_useSystemThemeCleanToolbarAndLiveSuggestions() {
    val defaults = BrowserPreferencesState()
    assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
    assertEquals(ToolbarShortcutAction.NONE, defaults.toolbarQuickAction1)
    assertTrue(defaults.searchSuggestionsEnabled)
    assertTrue(defaults.analyticsEnabled)
  }

  @Test
  fun searchSuggestionService_matchesActiveEngineAndSkipsUrls() {
    assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "google").contains("suggestqueries.google.com"))
    assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "google").contains("kotlin%20compose"))
    assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "duckduckgo").contains("duckduckgo.com/ac"))
    assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "bing").contains("api.bing.com/osjson.aspx"))
    assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "brave").contains("search.brave.com/api/suggest"))
    assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "wikipedia").contains("action=opensearch"))
    assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "custom_engine").contains("duckduckgo.com/ac"))

    assertFalse(SearchSuggestionService.shouldFetchRemoteSuggestions("a"))
    assertFalse(SearchSuggestionService.shouldFetchRemoteSuggestions("https://example.com"))
    assertFalse(SearchSuggestionService.shouldFetchRemoteSuggestions("github.com"))
    assertTrue(SearchSuggestionService.shouldFetchRemoteSuggestions("android browser"))
  }

  @Test
  fun newsFeedService_parsesRssItemsNumericEntitiesUniqueIdsAndRelativeTime() {
    val sampleRss = """
      <?xml version="1.0" encoding="UTF-8"?>
      <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/">
        <channel>
          <item>
            <title>Major Discovery in Quantum&#8217;s Future &#x2014; Tech - Tech Daily</title>
            <link>https://example.com/quantum-news</link>
            <description>&lt;p&gt;Researchers achieved a new milestone &amp;amp; published results.&lt;/p&gt;</description>
            <source>Tech Daily</source>
            <pubDate>Tue, 24 Nov 2026 18:00:00 GMT</pubDate>
            <media:thumbnail url="https://ichef.bbci.co.uk/ace/standard/240/cpsprodpb/photo.jpg" />
          </item>
          <item>
            <title>Invalid Javascript Link</title>
            <link>javascript:alert(1)</link>
          </item>
        </channel>
      </rss>
    """.trimIndent()

    val parsed = NewsFeedService.parseRssXml(sampleRss, NewsCategory.TECH)
    assertEquals(1, parsed.size)
    val article = parsed.first()
    assertEquals("TECH_https://example.com/quantum-news", article.id)
    assertEquals("Major Discovery in Quantum\u2019s Future \u2014 Tech", article.title)
    assertEquals("Tech Daily", article.source)
    assertEquals("Researchers achieved a new milestone & published results.", article.summary)
    assertEquals("https://ichef.bbci.co.uk/ace/standard/800/cpsprodpb/photo.jpg", article.imageUrl)
    assertTrue(article.publishedAtMillis > 0L)

    val now = article.publishedAtMillis + 90L * 60_000L
    assertEquals("1h ago", NewsFeedService.formatRelativeTime(article.publishedAtMillis, now))
  }

  @Test
  fun whitelistedSites_normalizeValidateAndBypassSubdomains() {
    assertEquals("example.com", SwiftShieldEngine.normalizeHost("www.Example.COM/news?a=1#top"))
    assertEquals("trusted.org", SwiftShieldEngine.normalizeHost("trusted.org:8080/page"))
    assertTrue(SwiftShieldEngine.isValidDomain("example.com"))
    assertTrue(SwiftShieldEngine.isValidDomain("sub.domain.co.uk"))
    assertFalse(SwiftShieldEngine.isValidDomain("localhost"))
    assertFalse(SwiftShieldEngine.isValidDomain("not a domain"))
    assertFalse(SwiftShieldEngine.isValidDomain(""))

    val engine = SwiftShieldEngine()
    engine.updateAllowlist(listOf("example.com"))
    assertFalse(engine.isSiteProtected("example.com"))
    assertFalse(engine.isSiteProtected("www.example.com"))
    assertFalse(engine.isSiteProtected("blog.example.com"))
    assertTrue(engine.isSiteProtected("notexample.com"))
    assertTrue(engine.isSiteProtected("other.org"))
  }

  @Test
  fun crashReportSanitizer_redactsUrlsEmailsAndSecretsAndGeneratesValidIds() {
    val raw = "Failed loading https://private.bank.example/login?token=abc123&password=secret for user@example.com"
    val sanitized = com.fevro.browser.data.CrashReportSanitizer.sanitizeText(raw, 500)
    assertFalse(sanitized.contains("private.bank.example"))
    assertFalse(sanitized.contains("user@example.com"))
    assertFalse(sanitized.contains("abc123"))
    assertFalse(sanitized.contains("secret"))
    assertTrue(sanitized.contains("[redacted-url]"))
    assertTrue(sanitized.contains("[redacted-email]"))

    val secretOnly = com.fevro.browser.data.CrashReportSanitizer.sanitizeText("auth=topsecret_99", 200)
    assertFalse(secretOnly.contains("topsecret_99"))
    assertTrue(secretOnly.contains("auth=[redacted]"))

    val screen = com.fevro.browser.data.CrashReportSanitizer.sanitizeScreenContext("web_browser!@#")
    assertEquals("web_browser", screen)

    val reportId = com.fevro.browser.data.CrashReportSanitizer.generateReportId()
    assertTrue(reportId.matches(Regex("^[a-zA-Z0-9_-]{1,128}$")))
    assertEquals(
      com.fevro.browser.data.CrashReportKind.APP_CRASH,
      com.fevro.browser.data.CrashReportKind.fromNameOrDefault("UNKNOWN")
    )
    assertEquals(
      com.fevro.browser.data.CrashReportKind.RENDERER_CRASH,
      com.fevro.browser.data.CrashReportKind.fromNameOrDefault("RENDERER_CRASH")
    )
  }

  @Test
  fun omniboxSuggestionRanker_ranksOpenTabsBookmarksHistoryAndInlineCompletion() {
    val openTabs = listOf(
      com.fevro.browser.viewmodel.TabSession(
        id = "tab-active",
        url = "https://news.ycombinator.com",
        title = "Hacker News"
      ),
      com.fevro.browser.viewmodel.TabSession(
        id = "tab-gh",
        url = "https://github.com/fevro/browser",
        title = "Fevro GitHub Repo"
      )
    )
    val bookmarks = listOf(
      com.fevro.browser.data.BookmarkEntity(
        id = 1L,
        title = "GitHub Home",
        url = "https://github.com",
        folder = "Dev",
        isSpeedDial = true
      )
    )
    val history = listOf(
      com.fevro.browser.data.HistoryEntity(
        id = 2L,
        title = "GitHub Issues",
        url = "https://github.com/issues",
        visitedAt = System.currentTimeMillis()
      )
    )

    val result = com.fevro.browser.engine.OmniboxSuggestionRanker.rank(
      rawQuery = "git",
      openTabs = openTabs,
      activeTabId = "tab-active",
      bookmarks = bookmarks,
      history = history,
      mostSearched = emptyList(),
      remoteSuggestions = listOf("github actions", "git cheat sheet"),
      searchEngineName = "Google"
    )

    assertEquals("github.com", result.inlineCompletion)
    assertTrue(result.suggestions.isNotEmpty())
    assertEquals(com.fevro.browser.viewmodel.SuggestionKind.OPEN_TAB, result.suggestions.first().kind)
    assertEquals("tab-gh", result.suggestions.first().tabId)
    assertTrue(result.suggestions.any { it.kind == com.fevro.browser.viewmodel.SuggestionKind.BOOKMARK })
    assertTrue(result.suggestions.any { it.kind == com.fevro.browser.viewmodel.SuggestionKind.HISTORY })
    assertTrue(result.suggestions.any { it.kind == com.fevro.browser.viewmodel.SuggestionKind.WEB_SEARCH })

    assertTrue(com.fevro.browser.engine.OmniboxSuggestionRanker.looksLikeUrl("github.com"))
    assertTrue(com.fevro.browser.engine.OmniboxSuggestionRanker.looksLikeUrl("https://example.org/test"))
    assertFalse(com.fevro.browser.engine.OmniboxSuggestionRanker.looksLikeUrl("kotlin coroutines guide"))
  }

  @Test
  fun importExportHelper_roundTripsNetscapeBookmarksHtmlAndChromeFirefoxCsv() {
    val bookmarks = listOf(
      com.fevro.browser.data.BookmarkEntity(
        id = 1L,
        title = "Fevro & Friends",
        url = "https://example.com/a?x=1&y=2",
        folder = "Work"
      ),
      com.fevro.browser.data.BookmarkEntity(
        id = 2L,
        title = "Kotlin Docs",
        url = "https://kotlinlang.org/docs/home.html",
        folder = "Dev"
      )
    )
    val html = com.fevro.browser.util.ImportExportHelper.exportBookmarksHtml(bookmarks)
    assertTrue(html.contains("NETSCAPE-Bookmark-file-1"))
    val parsedBookmarks = com.fevro.browser.util.ImportExportHelper.parseBookmarksHtml(html)
    assertEquals(2, parsedBookmarks.size)
    assertEquals("Fevro & Friends", parsedBookmarks[0].title)
    assertEquals("https://example.com/a?x=1&y=2", parsedBookmarks[0].url)
    assertEquals("Work", parsedBookmarks[0].folder)
    assertEquals("Dev", parsedBookmarks[1].folder)

    // Unsafe javascript: links must be ignored on import
    val maliciousHtml = """<DT><A HREF="javascript:alert(1)">Bad</A><DT><A HREF="https://safe.example">Safe</A>"""
    val safeOnly = com.fevro.browser.util.ImportExportHelper.parseBookmarksHtml(maliciousHtml)
    assertEquals(1, safeOnly.size)
    assertEquals("https://safe.example", safeOnly.first().url)

    // Chrome/Firefox CSV password round-trip with commas and quotes
    val creds = listOf(
      com.fevro.browser.data.SavedCredential(
        host = "accounts.example.com",
        originUrl = "https://accounts.example.com/login",
        username = "alice@example.com",
        password = "p@ss,with\"quotes!"
      )
    )
    val csv = com.fevro.browser.util.ImportExportHelper.exportPasswordsCsv(creds)
    val parsedCreds = com.fevro.browser.util.ImportExportHelper.parsePasswordsCsv(csv)
    assertEquals(1, parsedCreds.size)
    assertEquals("accounts.example.com", parsedCreds[0].host)
    assertEquals("alice@example.com", parsedCreds[0].username)
    assertEquals("p@ss,with\"quotes!", parsedCreds[0].password)
  }

  @Test
  fun localization_allLanguagesProvideCompleteNonBlankStrings() {
    com.fevro.browser.localization.AppLanguage.entries.forEach { lang ->
      val s = com.fevro.browser.localization.appStringsFor(lang)
      assertTrue(s.bookmarks.isNotBlank())
      assertTrue(s.downloads.isNotBlank())
      assertTrue(s.customTabNavigation.isNotBlank())
      assertTrue(s.reset.isNotBlank())
      assertTrue(s.setDefaultBrowserTitle.isNotBlank())
    }
  }
}
