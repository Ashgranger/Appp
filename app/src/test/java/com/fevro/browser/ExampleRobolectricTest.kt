package com.fevro.browser

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.fevro.browser.data.AppAnalyticsTracker
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.EncryptedPasswordStore
import com.fevro.browser.data.FeedbackStore
import com.fevro.browser.data.ThemeMode
import com.fevro.browser.engine.OmniboxMathEvaluator
import com.fevro.browser.engine.RenderingOptimizerScripts
import com.fevro.browser.engine.SafeBrowsingGuard
import com.fevro.browser.engine.SearchSuggestionService
import com.fevro.browser.engine.SwiftShieldEngine
import com.fevro.browser.engine.TrackerCategory
import com.fevro.browser.ui.screens.isApkDownload
import com.fevro.browser.viewmodel.BrowserViewModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Fevro`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Fevro", appName)
    }

    @Test
    fun `swift shield blocks subdomains and respects site allowlist`() {
        val shield = SwiftShieldEngine()
        assertTrue(shield.shouldBlock("https://ads.doubleclick.net/banner.js", "news.example.com"))
        assertFalse(shield.shouldBlock("https://news.example.com/article.html", "news.example.com"))

        shield.updateAllowlist(listOf("news.example.com"))
        assertFalse(shield.shouldBlock("https://ads.doubleclick.net/banner.js", "news.example.com"))
    }

    @Test
    fun `filter list parser handles hosts and EasyList syntax`() {
        val sample = """
            # Comment line
            ! AdBlock comment
            0.0.0.0 tracker.badads.io
            127.0.0.1 www.pixel.metrics.net
            ||promo.popups.org^${'$'}third-party
            localhost
        """.trimIndent()

        val parsed = SwiftShieldEngine.parseFilterListText(sample)
        assertEquals(listOf("tracker.badads.io", "pixel.metrics.net", "promo.popups.org"), parsed)
    }

    @Test
    fun `omnibox math evaluator solves expressions and ignores urls`() {
        assertEquals("400", OmniboxMathEvaluator.evaluate("(24 * 15) + 40"))
        assertEquals("16", OmniboxMathEvaluator.evaluate("2^4"))
        assertNull(OmniboxMathEvaluator.evaluate("10 / 0"))
        assertNull(OmniboxMathEvaluator.evaluate("https://example.com"))
        assertNull(OmniboxMathEvaluator.evaluate("42"))
    }

    @Test
    fun `swift shield strips tracking parameters while preserving functional query params`() {
        val shield = SwiftShieldEngine()
        val dirty = "https://example.com/article?id=42&utm_source=twitter&utm_medium=social&fbclid=abc123&gclid=xyz&page=2"
        val res = shield.sanitizeTrackingParameters(dirty)
        assertEquals(4, res.strippedCount)
        assertTrue(res.cleanUrl.contains("id=42"))
        assertTrue(res.cleanUrl.contains("page=2"))
        assertFalse(res.cleanUrl.contains("utm_source"))
        assertFalse(res.cleanUrl.contains("fbclid"))
        assertFalse(res.cleanUrl.contains("gclid"))
    }

    @Test
    fun `swift shield blocks popup redirect domains and ad script heuristics`() {
        val shield = SwiftShieldEngine()
        assertTrue(shield.isPopupOrAdRedirect("https://go.popads.net/popunder?id=1", "news.example.com"))
        assertFalse(shield.isPopupOrAdRedirect("https://news.example.com/sports", "news.example.com"))
        assertTrue(shield.shouldBlock("https://cdn.unknown-site.net/scripts/prebid.js", "news.example.com"))
        // Tracker blocker is OFF by default; enabling it blocks telemetry endpoints
        assertFalse(shield.shouldBlock("https://telemetry.unknown-site.net/v1/event", "news.example.com"))
        shield.updatePreferences(BrowserPreferencesState(blockTrackers = true))
        assertTrue(shield.shouldBlock("https://telemetry.unknown-site.net/v1/event", "news.example.com"))
    }

    @Test
    fun `swift shield youtube bypass uses exact subdomain match only`() {
        val shield = SwiftShieldEngine()
        assertFalse(shield.shouldBlock("https://www.youtube.com/watch?v=abc", "youtube.com"))
        // Ad-looking domain merely containing "youtube.com" must NOT bypass blocking
        assertTrue(shield.shouldBlock("https://ads-youtube.com/scripts/prebid.js", "news.example.com"))
        // Trailing FQDN dot normalized cleanly
        assertEquals("doubleclick.net", SwiftShieldEngine.normalizeHost("https://doubleclick.net./ad.js"))
    }

    @Test
    fun `swift shield blocks modern on-site trackers and js tracker guard covers sendBeacon and ping`() {
        val shield = SwiftShieldEngine()
        shield.updatePreferences(BrowserPreferencesState(blockTrackers = true))
        assertTrue(shield.shouldBlock("https://www.facebook.com/tr?id=12345&ev=PageView", "shop.example.com"))
        assertTrue(shield.shouldBlock("https://connect.facebook.net/en_US/fbevents.js", "shop.example.com"))
        assertTrue(shield.shouldBlock("https://static.cloudflareinsights.com/beacon.min.js", "blog.example.com"))
        assertTrue(shield.shouldBlock("https://analytics.proxy.example.org/g/collect?v=2&tid=G-123", "blog.example.com"))
        assertTrue(shield.shouldBlock("https://blog.example.com/_vercel/insights/script.js", "blog.example.com"))
        assertFalse(shield.shouldBlock("https://blog.example.com/articles/latest", "blog.example.com"))

        val js = RenderingOptimizerScripts.buildPrivacyHardeningScript(
            blockWebRtcLeak = false,
            antiFingerprint = false,
            blockTrackers = true
        )
        assertTrue(js.contains("navigator.sendBeacon"))
        assertTrue(js.contains("a[ping]"))
    }

    @Test
    fun `swift shield evaluateRequest attributes companies and enforces per-site tracker exceptions`() {
        val shield = SwiftShieldEngine()
        val gaUri = Uri.parse("https://www.google-analytics.com/g/collect?v=2")
        val adUri = Uri.parse("https://ads.doubleclick.net/banner.js")
        val customThirdPartyUri = Uri.parse("https://cdn.partner-widget.example.org/app.js")

        // By default: Ad blocker is ON, Tracker blocker is OFF
        assertTrue(shield.evaluateRequest(adUri, "shop.example.com").blocked)
        assertFalse(shield.evaluateRequest(gaUri, "shop.example.com").blocked)

        // When tracker blocker is enabled: Google Analytics blocked & attributed to Google / ANALYTICS
        shield.updatePreferences(BrowserPreferencesState(blockTrackers = true))
        val defaultDecision = shield.evaluateRequest(gaUri, "shop.example.com")
        assertTrue(defaultDecision.blocked)
        assertTrue(defaultDecision.isKnownTrackerOrAd)
        assertEquals("Google", defaultDecision.company)
        assertEquals(TrackerCategory.ANALYTICS, defaultDecision.category)

        // Per-site exceptions: allow google-analytics.com on shop.example.com ONLY,
        // and force-block cdn.partner-widget.example.org on shop.example.com ONLY.
        shield.updateSiteTrackerExceptions(
            mapOf(
                "shop.example.com" to mapOf(
                    "google-analytics.com" to true,
                    "cdn.partner-widget.example.org" to false
                )
            )
        )

        val allowedOnShop = shield.evaluateRequest(gaUri, "shop.example.com")
        assertFalse(allowedOnShop.blocked)
        assertTrue(allowedOnShop.allowedBySiteRule)
        assertTrue(allowedOnShop.isKnownTrackerOrAd)
        assertEquals("Google", allowedOnShop.company)

        // Still blocked on other sites!
        val blockedOnNews = shield.evaluateRequest(gaUri, "news.example.com")
        assertTrue(blockedOnNews.blocked)
        assertFalse(blockedOnNews.allowedBySiteRule)

        // Force-blocked custom domain on shop.example.com only
        val forceBlockedOnShop = shield.evaluateRequest(customThirdPartyUri, "shop.example.com")
        assertTrue(forceBlockedOnShop.blocked)
        assertTrue(forceBlockedOnShop.isKnownTrackerOrAd)

        val untouchedOnNews = shield.evaluateRequest(customThirdPartyUri, "news.example.com")
        assertFalse(untouchedOnNews.blocked)
    }

    @Test
    fun `safe browsing guard handles trailing dots regional brands and idn correctly`() {
        // Legitimate regional brands & clean single-script IDNs must NOT be false-positived
        assertNull(SafeBrowsingGuard.evaluateUrl("https://www.amazon.de/dp/B0001"))
        assertNull(SafeBrowsingGuard.evaluateUrl("https://www.google.co.uk/search?q=kotlin"))
        assertNull(SafeBrowsingGuard.evaluateUrl("https://www.paypal.co.uk/signin"))
        assertNull(SafeBrowsingGuard.evaluateUrl("https://xn--mnchen-3ya.de/news")) // münchen.de

        // Trailing-dot lookalike and brand-phishing hosts must be caught
        assertNotNull(SafeBrowsingGuard.evaluateUrl("https://paypal-verify-login.evil.com./auth"))
        // Mixed-script / Cyrillic confusable IDN lookalike must be caught
        assertNotNull(SafeBrowsingGuard.evaluateUrl("https://xn--pypal-4ve.com/login")) // Cyrillic 'а' in paypal
    }

    @Test
    fun `encrypted password store enforces exact origin isolation and respects never-save`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val testPrefs = context.getSharedPreferences("fevro_unit_test_vault", Context.MODE_PRIVATE)
        testPrefs.edit().clear().commit()
        val store = EncryptedPasswordStore(context, testPrefs)

        val saved = requireNotNull(
            store.upsertCredential("https://www.github.com/login", "https://www.github.com/login", "dev@example.com", "Secret!123")
        )
        assertEquals("www.github.com", saved.host)
        assertEquals(1, store.credentialsFlow.value.size)
        assertTrue(store.hasExactCredential("www.github.com", "dev@example.com", "Secret!123"))

        // Exact host match succeeds; sibling subdomains and apex without www must stay isolated
        assertEquals(1, store.findForHost("https://www.github.com/settings").size)
        assertTrue(store.findForHost("https://gist.github.com/auth").isEmpty())
        assertTrue(store.findForHost("https://github.com/login").isEmpty())

        // Update existing credential for same exact host+username
        store.upsertCredential("www.github.com", "https://www.github.com/login", "dev@example.com", "NewPass!456")
        assertEquals(1, store.credentialsFlow.value.size)
        assertEquals("NewPass!456", store.findForHost("www.github.com").first().password)

        // Never-save list
        store.addNeverSaveHost("https://bank.example.org/signin")
        assertTrue(store.isHostNeverSave("bank.example.org"))
        store.removeNeverSaveHost("bank.example.org")
        assertFalse(store.isHostNeverSave("bank.example.org"))

        // Delete
        store.deleteCredential(saved.id)
        assertTrue(store.credentialsFlow.value.isEmpty())
    }

    @Test
    fun `strong password generator respects length and character sets`() {
        val generated = EncryptedPasswordStore.generateStrongPassword(
            length = 20,
            includeUppercase = true,
            includeDigits = true,
            includeSymbols = true
        )
        assertEquals(20, generated.length)
        assertTrue(generated.any { it.isLowerCase() })
        assertTrue(generated.any { it.isUpperCase() })
        assertTrue(generated.any { it.isDigit() })
        assertTrue(generated.any { !it.isLetterOrDigit() })
    }

    @Test
    fun `autofill script checks exact origin quotes special characters and apk detector identifies apps`() {
        val script = RenderingOptimizerScripts.buildPasswordAutofillScript(
            username = "user\"'test",
            password = "p@ss\\word\"1",
            expectedOrigin = "https://accounts.example.com"
        )
        assertTrue(script.contains("setNativeValue"))
        assertTrue(script.contains("HTMLInputElement"))
        assertTrue(script.contains("window.location.origin"))
        assertTrue(script.contains("currentOrigin !== expectedOrigin"))
        assertTrue(script.contains("https://accounts.example.com"))

        assertTrue(isApkDownload("SwiftApp_v2.apk", "application/octet-stream"))
        assertTrue(isApkDownload("bundle.xapk", ""))
        assertTrue(isApkDownload("installer", "application/vnd.android.package-archive"))
        assertFalse(isApkDownload("report.pdf", "application/pdf"))
    }

    @Test
    fun `feedback store saves entries locally`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = FeedbackStore(context)
        val entry = store.submit(5, "Passwords", "Fast local autofill!")
        assertEquals(5, entry.rating)
        assertEquals("Passwords", entry.category)
        assertTrue(store.entriesFlow.value.any { it.id == entry.id })
    }

    @Test
    fun `firebase feedback and crash report repositories resolve named firestore database`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val expectedDbId = context.getString(R.string.firestore_database_id).trim()
        assertTrue(expectedDbId.isNotBlank())

        val feedbackRepo = com.fevro.browser.data.FirebaseFeedbackRepository(context)
        val feedbackDb = feedbackRepo.resolveFirestoreOrNull()
        assertNotNull("Expected FirebaseFeedbackRepository to resolve Firestore DB", feedbackDb)

        val crashRepo = com.fevro.browser.data.FirebaseCrashReportRepository(context)
        val crashDb = crashRepo.resolveFirestoreOrNull()
        assertNotNull("Expected FirebaseCrashReportRepository to resolve Firestore DB", crashDb)
    }

    @Test
    fun `analytics tracker records sessions streaks downloads and excludes incognito`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tracker = AppAnalyticsTracker(context)
        tracker.resetLocalStats()

        val dayMillis = 24L * 60L * 60L * 1000L
        val today = System.currentTimeMillis()
        val yesterday = today - dayMillis

        tracker.recordAppOpen(nowMillis = yesterday)
        tracker.recordAppOpen(nowMillis = today)
        tracker.recordAppOpen(nowMillis = today)

        tracker.recordPageVisit(isIncognito = false)
        tracker.recordPageVisit(isIncognito = true) // Must be excluded

        tracker.recordDownloadStarted("app_release.apk", "application/vnd.android.package-archive", isApk = true)
        tracker.recordDownloadStarted("guide.pdf", "application/pdf", isApk = false)

        tracker.recordPasswordSaved()
        tracker.recordPasswordAutofilled()

        val metrics = tracker.metricsFlow.value
        assertEquals(3, metrics.totalSessions)
        assertEquals(2, metrics.activeDaysCount)
        assertEquals(2, metrics.currentStreakDays)
        assertEquals(7, metrics.last7Days.size)
        assertEquals(2, metrics.last7Days.last().sessions)
        assertEquals(1, metrics.totalPagesVisited)
        assertEquals(2, metrics.totalDownloadsStarted)
        assertEquals(1, metrics.apkDownloadsStarted)
        assertEquals(1, metrics.passwordsSavedCount)
        assertEquals(1, metrics.autofillUsesCount)

        // Reset clears counters while preserving install timestamp
        val installTime = metrics.firstInstalledAt
        assertTrue(installTime > 0L)
        tracker.resetLocalStats(nowMillis = today)
        val afterReset = tracker.metricsFlow.value
        assertEquals(installTime, afterReset.firstInstalledAt)
        assertEquals(0, afterReset.totalSessions)
        assertEquals(0, afterReset.totalDownloadsStarted)
        assertEquals(0, afterReset.totalPagesVisited)
    }

    @Test
    fun `analytics tracker emits zero events for incognito tabs and activity`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val loggedEvents = mutableListOf<Pair<String, android.os.Bundle?>>()
        val tracker = AppAnalyticsTracker(context) { name, params ->
            loggedEvents.add(name to params)
        }
        tracker.resetLocalStats()

        tracker.recordTabOpened(isIncognito = true, isPopupChild = false)
        tracker.recordTabOpened(isIncognito = true, isPopupChild = true)
        tracker.recordTabSwitched(source = "switcher", isIncognito = true)
        tracker.recordSearch(engineId = "google", isIncognito = true)
        tracker.recordPageVisit(isIncognito = true)
        tracker.recordFeatureUsed(feature = "reader_view", isIncognito = true)
        tracker.recordScreenView(screenName = "web_browser", isIncognito = true)
        tracker.recordAdsBlocked(increment = 25L, isIncognito = true)
        tracker.recordDownloadStarted("secret.pdf", "application/pdf", isApk = false, isIncognito = true)

        assertTrue(loggedEvents.isEmpty())
        assertEquals(0, tracker.metricsFlow.value.totalDownloadsStarted)
        assertEquals(0, tracker.metricsFlow.value.totalPagesVisited)

        tracker.recordTabOpened(isIncognito = false, isPopupChild = false)
        assertEquals(1, loggedEvents.size)
        val (eventName, params) = loggedEvents.single()
        assertEquals("tab_opened", eventName)
        assertEquals("manual", params?.getString("source"))
        assertFalse(params?.containsKey("mode") == true)

        // Disabling analytics collection suppresses subsequent remote events
        tracker.setAnalyticsCollectionEnabled(false)
        tracker.recordTabOpened(isIncognito = false, isPopupChild = false)
        assertEquals(1, loggedEvents.size)
    }

    @Test
    fun `analytics tracker always syncs firebase collection state on first call`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val syncedStates = mutableListOf<Boolean>()
        val tracker = AppAnalyticsTracker(
            context = context,
            sdkCollectionSyncSink = { syncedStates.add(it) }
        )

        // First call with true must still push to Firebase SDK to override any persisted opt-out
        tracker.setAnalyticsCollectionEnabled(true)
        assertEquals(listOf(true), syncedStates)

        // Repeated identical call is deduplicated
        tracker.setAnalyticsCollectionEnabled(true)
        assertEquals(listOf(true), syncedStates)

        // Toggling off and back on syncs both transitions
        tracker.setAnalyticsCollectionEnabled(false)
        tracker.setAnalyticsCollectionEnabled(true)
        assertEquals(listOf(true, false, true), syncedStates)
    }

    @Test
    fun `analytics tracker records option usage locally and remotely while excluding incognito`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val loggedEvents = mutableListOf<Pair<String, android.os.Bundle?>>()
        val tracker = AppAnalyticsTracker(context) { name, params ->
            loggedEvents.add(name to params)
        }
        tracker.resetLocalStats()

        tracker.recordOptionUsed(option = "Eye Care-On", section = "Advanced Tools", isIncognito = false)
        tracker.recordOptionUsed(option = "eye_care_on", section = "advanced_tools", isIncognito = false)
        tracker.recordOptionUsed(option = "voice_search", section = "search_bar", isIncognito = false)
        tracker.recordOptionUsed(option = "print_pdf", section = "advanced_tools", isIncognito = true)

        assertEquals(3, loggedEvents.size)
        assertEquals("option_used", loggedEvents[0].first)
        assertEquals("eye_care_on", loggedEvents[0].second?.getString("option"))
        assertEquals("advanced_tools", loggedEvents[0].second?.getString("section"))
        assertEquals("voice_search", loggedEvents[2].second?.getString("option"))
        assertEquals("search_bar", loggedEvents[2].second?.getString("section"))

        val counts = tracker.getOptionUsageCounts()
        assertEquals(2, counts["advanced_tools:eye_care_on"])
        assertEquals(1, counts["search_bar:voice_search"])
        assertFalse(counts.containsKey("advanced_tools:print_pdf"))

        tracker.resetLocalStats()
        assertTrue(tracker.getOptionUsageCounts().isEmpty())
    }

    @Test
    fun `analytics drops sensitive tokens and keeps app collection active across modes`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val syncedStates = mutableListOf<Boolean>()
        val loggedEvents = mutableListOf<Pair<String, android.os.Bundle?>>()
        val tracker = AppAnalyticsTracker(
            context = context,
            sdkCollectionSyncSink = { syncedStates.add(it) },
            eventSink = { name, params -> loggedEvents.add(name to params) }
        )
        tracker.resetLocalStats()
        tracker.setAnalyticsCollectionEnabled(true)
        assertEquals(listOf(true), syncedStates)

        // App-level session analytics continue normally and never disable SDK collection
        tracker.recordAppOpen()
        assertEquals(1, tracker.metricsFlow.value.totalSessions)
        assertTrue(loggedEvents.any { it.first == "app_open" })
        loggedEvents.clear()

        // Any URL, email, query string, or path is strictly dropped before reaching Firebase
        tracker.recordOptionUsed(option = "https://secret.example/path", section = "menu")
        tracker.recordFeatureUsed(feature = "user@example.com")
        tracker.recordScreenView(screenName = "search?q=private")
        tracker.recordSearch(engineId = "google.com/search?q=cat", isIncognito = false)
        assertTrue(loggedEvents.isEmpty())
        assertTrue(tracker.getOptionUsageCounts().isEmpty())

        // Incognito browsing actions still emit zero events and never touch local stats
        tracker.recordPasswordSaved(isIncognito = true)
        tracker.recordPasswordAutofilled(isIncognito = true)
        assertTrue(loggedEvents.isEmpty())
        assertEquals(0, tracker.metricsFlow.value.passwordsSavedCount)
        assertEquals(0, tracker.metricsFlow.value.autofillUsesCount)
    }

    @Test
    fun `default browser preferences use System theme and live search suggestions`() {
        val defaults = BrowserPreferencesState()
        assertEquals(ThemeMode.SYSTEM, defaults.themeMode)
        assertTrue(defaults.searchSuggestionsEnabled)
        assertTrue(defaults.blockAds)
        assertFalse(defaults.blockTrackers)
    }

    @Test
    fun `search suggestion service matches engine endpoints and skips urls`() {
        assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "google").contains("suggestqueries.google.com"))
        assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "duckduckgo").contains("duckduckgo.com/ac"))
        assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "bing").contains("api.bing.com/osjson.aspx"))
        assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "brave").contains("search.brave.com/api/suggest"))
        assertTrue(SearchSuggestionService.buildSuggestionUrl("kotlin compose", "wikipedia").contains("action=opensearch"))

        assertFalse(SearchSuggestionService.shouldFetchRemoteSuggestions("a"))
        assertFalse(SearchSuggestionService.shouldFetchRemoteSuggestions("https://example.com"))
        assertFalse(SearchSuggestionService.shouldFetchRemoteSuggestions("github.com"))
        assertTrue(SearchSuggestionService.shouldFetchRemoteSuggestions("android browser"))
    }

    @Test
    fun `search suggestion parser handles OpenSearch arrays and DuckDuckGo phrase objects`() {
        val openSearchJson = """["android", ["android", "android studio", "android 16", "android studio"]]"""
        val parsedOpenSearch = SearchSuggestionService.parseSuggestionsJson(openSearchJson, "android")
        assertEquals(listOf("android studio", "android 16"), parsedOpenSearch)

        val ddgJson = """[{"phrase":"privacy"},{"phrase":"privacy browser"},{"phrase":"privacy tips"}]"""
        val parsedDdg = SearchSuggestionService.parseSuggestionsJson(ddgJson, "privacy")
        assertEquals(listOf("privacy browser", "privacy tips"), parsedDdg)

        assertTrue(SearchSuggestionService.parseSuggestionsJson("invalid", "test").isEmpty())
    }

    @Test
    fun `reader json parser extracts editorial blocks and stripped clutter metadata`() {
        val sampleJson = """
            {
              "title": "Clean Reading Mode",
              "byline": "Jane Doe",
              "publishedDate": "2026-11-24",
              "siteName": "example.com",
              "leadImageUrl": "https://example.com/hero.jpg",
              "strippedClutterCount": 14,
              "wordCount": 420,
              "blocks": [
                {"kind": "heading", "text": "Introduction"},
                {"kind": "paragraph", "text": "Readable article prose without sidebars."},
                {"kind": "quote", "text": "Simplicity is prerequisite for reliability."},
                {"kind": "list_item", "text": "Strips ads and navbars"},
                {"kind": "code", "text": "val clean = true"}
              ]
            }
        """.trimIndent()

        val article = BrowserViewModel.parseReaderJson(sampleJson, "https://example.com/post", "Fallback Title")
        assertNotNull(article)
        assertEquals("Clean Reading Mode", article!!.title)
        assertEquals("Jane Doe", article.byline)
        assertEquals("2026-11-24", article.publishedDate)
        assertEquals("https://example.com/hero.jpg", article.leadImageUrl)
        assertEquals(14, article.strippedClutterCount)
        assertEquals(5, article.blocks.size)
        assertEquals(3, article.readingMinutes)
    }

    @Test
    fun `privacy consent store defaults to false and persists acceptance`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.fevro.browser.ui.components.PrivacyConsentStore.reset(context)
        assertFalse(com.fevro.browser.ui.components.PrivacyConsentStore.isAccepted(context))

        com.fevro.browser.ui.components.PrivacyConsentStore.markAccepted(context)
        assertTrue(com.fevro.browser.ui.components.PrivacyConsentStore.isAccepted(context))

        assertEquals("ashgranger", com.fevro.browser.ui.components.PrivacyPolicyConfig.DEVELOPER_NAME)
        assertEquals("https://ashgranger.github.io/Pry/", com.fevro.browser.ui.components.PrivacyPolicyConfig.PRIVACY_POLICY_URL)
        assertTrue(com.fevro.browser.ui.components.PrivacyPolicyConfig.shouldDefaultToChinese(chinaMainlandEdition = true, locale = java.util.Locale.US))
        assertTrue(com.fevro.browser.ui.components.PrivacyPolicyConfig.shouldDefaultToChinese(chinaMainlandEdition = false, locale = java.util.Locale.SIMPLIFIED_CHINESE))
        assertFalse(com.fevro.browser.ui.components.PrivacyPolicyConfig.shouldDefaultToChinese(chinaMainlandEdition = false, locale = java.util.Locale.US))
    }

    @Test
    fun `china mainland edition defaults use mainland-accessible sites and search engines`() {
        val cnSpeedDials = com.fevro.browser.data.BrowserRepository.defaultSpeedDialBookmarks(chinaEdition = true)
        assertTrue(cnSpeedDials.isNotEmpty())
        assertTrue(cnSpeedDials.any { it.url.contains("baidu.com") })
        assertTrue(cnSpeedDials.any { it.url.contains("cn.bing.com") })
        assertFalse(cnSpeedDials.any { it.url.contains("google.com") || it.url.contains("youtube.com") || it.url.contains("reddit.com") })

        val cnEngines = com.fevro.browser.data.BrowserRepository.CHINA_SEARCH_ENGINES
        assertEquals("baidu", cnEngines.first().id)
        assertTrue(cnEngines.any { it.id == "bing_cn" })
        assertTrue(SearchSuggestionService.buildSuggestionUrl("天气", "baidu").contains("suggestion.baidu.com"))
        assertTrue(SearchSuggestionService.buildSuggestionUrl("天气", "bing_cn").contains("cn.bing.com/osjson.aspx"))
    }

    @Test
    fun `region detector distinguishes Chinese Mainland from non-China global users`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.fevro.browser.data.RegionDetector.resetForTesting(context)

        // Default Main World build keeps Firebase Analytics active with zero China auto-detect rules
        assertFalse(BuildConfig.APPGALLERY_EDITION)
        assertTrue(BuildConfig.FIREBASE_ANALYTICS_ENABLED)
        assertFalse(com.fevro.browser.data.RegionDetector.isAutoDetectionEnabled)
        assertFalse(com.fevro.browser.data.RegionDetector.init(context))

        // Mainland China signals (even with English locale on Wi-Fi-only device!)
        assertTrue(
            com.fevro.browser.data.RegionDetector.isOfflineChinaMainland(
                forceBuildFlag = false,
                simCountryIso = "",
                networkCountryIso = "",
                timeZoneId = "Asia/Shanghai",
                localeCountry = "US"
            )
        )
        assertTrue(
            com.fevro.browser.data.RegionDetector.isOfflineChinaMainland(
                forceBuildFlag = false,
                simCountryIso = "cn",
                networkCountryIso = "",
                timeZoneId = "UTC",
                localeCountry = "US"
            )
        )
        assertTrue(
            com.fevro.browser.data.RegionDetector.isOfflineChinaMainland(
                forceBuildFlag = false,
                simCountryIso = "",
                networkCountryIso = "",
                timeZoneId = "UTC",
                localeCountry = "CN"
            )
        )

        // Non-China users (including HK, TW, SG, India, Europe, US) stay on Global defaults
        assertFalse(
            com.fevro.browser.data.RegionDetector.isOfflineChinaMainland(
                forceBuildFlag = false,
                simCountryIso = "in",
                networkCountryIso = "in",
                timeZoneId = "Asia/Kolkata",
                localeCountry = "IN"
            )
        )
        assertFalse(
            com.fevro.browser.data.RegionDetector.isOfflineChinaMainland(
                forceBuildFlag = false,
                simCountryIso = "hk",
                networkCountryIso = "hk",
                timeZoneId = "Asia/Hong_Kong",
                localeCountry = "HK"
            )
        )
        assertFalse(
            com.fevro.browser.data.RegionDetector.isOfflineChinaMainland(
                forceBuildFlag = false,
                simCountryIso = "tw",
                networkCountryIso = "tw",
                timeZoneId = "Asia/Taipei",
                localeCountry = "TW"
            )
        )
        assertFalse(
            com.fevro.browser.data.RegionDetector.isOfflineChinaMainland(
                forceBuildFlag = false,
                simCountryIso = "sg",
                networkCountryIso = "sg",
                timeZoneId = "Asia/Singapore",
                localeCountry = "SG"
            )
        )

        // Runtime flip updates built-in search engines & !tr bang dynamically
        com.fevro.browser.data.RegionDetector.setChinaMainlandForTesting(context, true)
        assertEquals("baidu", com.fevro.browser.data.BrowserRepository.BUILT_IN_SEARCH_ENGINES.first().id)
        assertTrue(
            com.fevro.browser.engine.OmniboxBangsEngine.parseBangQuery("!tr hello")!!
                .resolvedUrl.contains("cn.bing.com/translator")
        )

        com.fevro.browser.data.RegionDetector.setChinaMainlandForTesting(context, false)
        assertEquals("google", com.fevro.browser.data.BrowserRepository.BUILT_IN_SEARCH_ENGINES.first().id)
        assertTrue(
            com.fevro.browser.engine.OmniboxBangsEngine.parseBangQuery("!tr hello")!!
                .resolvedUrl.contains("translate.google.com")
        )
        com.fevro.browser.data.RegionDetector.resetForTesting(context)
    }
}




