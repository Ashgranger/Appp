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
}
