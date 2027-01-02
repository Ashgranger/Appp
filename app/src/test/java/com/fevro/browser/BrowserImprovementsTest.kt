package com.fevro.browser

import com.fevro.browser.data.EncryptedPasswordStore
import com.fevro.browser.engine.BrowserEngineGuards
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class BrowserImprovementsTest {

    @Test
    fun externalSchemeDescriptionsAndAllowedListWork() {
        assertTrue(BrowserEngineGuards.isAllowedExternalAppScheme("upi"))
        assertTrue(BrowserEngineGuards.isAllowedExternalAppScheme("whatsapp"))
        assertTrue(BrowserEngineGuards.isAllowedExternalAppScheme("tg"))
        assertTrue(BrowserEngineGuards.isAllowedExternalAppScheme("mailto"))
        assertFalse(BrowserEngineGuards.isAllowedExternalAppScheme("javascript"))
        assertFalse(BrowserEngineGuards.isAllowedExternalAppScheme("file"))
        assertEquals("Payment app", BrowserEngineGuards.describeExternalScheme("upi"))
        assertEquals("WhatsApp", BrowserEngineGuards.describeExternalScheme("whatsapp"))
        assertEquals("Telegram", BrowserEngineGuards.describeExternalScheme("tg"))
    }

    @Test
    fun sanitizeExternalFallbackUrlAllowsOnlyHttpAndHttps() {
        assertEquals(
            "https://example.com/app",
            BrowserEngineGuards.sanitizeExternalFallbackUrl("https://example.com/app")
        )
        assertEquals(
            "http://example.com/fallback",
            BrowserEngineGuards.sanitizeExternalFallbackUrl("http://example.com/fallback")
        )
        assertNull(BrowserEngineGuards.sanitizeExternalFallbackUrl("javascript:alert(1)"))
        assertNull(BrowserEngineGuards.sanitizeExternalFallbackUrl("intent://evil#Intent;end"))
        assertNull(BrowserEngineGuards.sanitizeExternalFallbackUrl("file:///etc/passwd"))
        assertNull(BrowserEngineGuards.sanitizeExternalFallbackUrl("   "))
    }

    @Test
    fun autofillOriginMatcherAllowsExactAndSingleWwwPairOnly() {
        assertTrue(
            EncryptedPasswordStore.isEquivalentOriginForAutofill(
                savedUrlOrHost = "https://example.com/login",
                activeUrl = "https://example.com/account"
            )
        )
        assertTrue(
            EncryptedPasswordStore.isEquivalentOriginForAutofill(
                savedUrlOrHost = "https://example.com/login",
                activeUrl = "https://www.example.com/login"
            )
        )
        assertTrue(
            EncryptedPasswordStore.isEquivalentOriginForAutofill(
                savedUrlOrHost = "www.example.com",
                activeUrl = "https://example.com/signin"
            )
        )
        // Reject arbitrary subdomains
        assertFalse(
            EncryptedPasswordStore.isEquivalentOriginForAutofill(
                savedUrlOrHost = "https://example.com",
                activeUrl = "https://evil.example.com/login"
            )
        )
        // Reject HTTP downgrade or non-HTTPS active page
        assertFalse(
            EncryptedPasswordStore.isEquivalentOriginForAutofill(
                savedUrlOrHost = "https://example.com",
                activeUrl = "http://example.com/login"
            )
        )
        assertFalse(
            EncryptedPasswordStore.isEquivalentOriginForAutofill(
                savedUrlOrHost = "http://example.com",
                activeUrl = "https://example.com/login"
            )
        )
        // Reject mismatched ports
        assertFalse(
            EncryptedPasswordStore.isEquivalentOriginForAutofill(
                savedUrlOrHost = "https://example.com:8443",
                activeUrl = "https://example.com/login"
            )
        )
    }

    @Test
    fun stripSingleLeadingWwwPreservesSubdomains() {
        assertEquals("example.com", EncryptedPasswordStore.stripSingleLeadingWww("www.example.com"))
        assertEquals("www.example.com", EncryptedPasswordStore.stripSingleLeadingWww("www.www.example.com"))
        assertEquals("mail.example.com", EncryptedPasswordStore.stripSingleLeadingWww("mail.example.com"))
        assertEquals("example.com", EncryptedPasswordStore.stripSingleLeadingWww("EXAMPLE.COM."))
    }

    @Test
    fun buildHttpFallbackUrlOnlyConvertsValidHttpsUrls() {
        assertEquals(
            "http://legacy.example.com/page?a=1",
            BrowserEngineGuards.buildHttpFallbackUrl("https://legacy.example.com/page?a=1")
        )
        assertNull(BrowserEngineGuards.buildHttpFallbackUrl("http://example.com"))
        assertNull(BrowserEngineGuards.buildHttpFallbackUrl("javascript:alert(1)"))
        assertNull(BrowserEngineGuards.buildHttpFallbackUrl("not a url"))
    }

    @Test
    fun legacyStandardDefaultsMigrationRunsOnceAndPreservesCustomOrStrictProfiles() {
        assertTrue(
            com.fevro.browser.data.BrowserPreferencesStore.shouldMigrateLegacyStandardDefaults(
                alreadyMigrated = false,
                privacyLevel = com.fevro.browser.data.PrivacyLevel.STANDARD,
                blockThirdPartyCookies = true,
                mixedContentPolicy = com.fevro.browser.data.MixedContentPolicy.NEVER_ALLOW,
                enableWebRtcProtection = true,
                enableAntiFingerprinting = true
            )
        )
        assertFalse(
            com.fevro.browser.data.BrowserPreferencesStore.shouldMigrateLegacyStandardDefaults(
                alreadyMigrated = true,
                privacyLevel = com.fevro.browser.data.PrivacyLevel.STANDARD,
                blockThirdPartyCookies = true,
                mixedContentPolicy = com.fevro.browser.data.MixedContentPolicy.NEVER_ALLOW,
                enableWebRtcProtection = true,
                enableAntiFingerprinting = true
            )
        )
        assertFalse(
            com.fevro.browser.data.BrowserPreferencesStore.shouldMigrateLegacyStandardDefaults(
                alreadyMigrated = false,
                privacyLevel = com.fevro.browser.data.PrivacyLevel.STRICT,
                blockThirdPartyCookies = true,
                mixedContentPolicy = com.fevro.browser.data.MixedContentPolicy.NEVER_ALLOW,
                enableWebRtcProtection = true,
                enableAntiFingerprinting = true
            )
        )
        assertFalse(
            com.fevro.browser.data.BrowserPreferencesStore.shouldMigrateLegacyStandardDefaults(
                alreadyMigrated = false,
                privacyLevel = com.fevro.browser.data.PrivacyLevel.STANDARD,
                blockThirdPartyCookies = true,
                mixedContentPolicy = com.fevro.browser.data.MixedContentPolicy.COMPATIBILITY,
                enableWebRtcProtection = true,
                enableAntiFingerprinting = true
            )
        )
    }

    @Test
    fun defaultBrowserPromptRequiresDeepUsageAndRespectsAutoDismiss() {
        val dayMs = com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.DAY_MS
        val firstSeen = 1_000_000L
        val afterTwoDays = firstSeen + (2L * dayMs)

        // Deep usage required even after 2 days
        assertFalse(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                autoDismissedThisSession = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 5,
                totalPagesVisited = 10,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        assertFalse(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                autoDismissedThisSession = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 2,
                totalPagesVisited = 30,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        // Before 2 days: hidden
        assertFalse(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                autoDismissedThisSession = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 5,
                totalPagesVisited = 20,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays - 1L
            )
        )
        // At 2 days: eligible once
        assertTrue(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                autoDismissedThisSession = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 5,
                totalPagesVisited = 20,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        // While active in the same session, stays visible even after recording lastShownAtMs
        assertTrue(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                autoDismissedThisSession = false,
                activeThisSession = true,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 5,
                totalPagesVisited = 20,
                firstSeenAtMs = firstSeen,
                lastShownAtMs = afterTwoDays,
                shownCount = 1,
                nowMs = afterTwoDays
            )
        )
        // Auto-dismissed this session: hidden
        assertFalse(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                autoDismissedThisSession = true,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 10,
                totalPagesVisited = 50,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        // After 1st show: hidden for 3 full days
        assertFalse(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 10,
                totalPagesVisited = 50,
                firstSeenAtMs = firstSeen,
                lastShownAtMs = afterTwoDays,
                shownCount = 1,
                nowMs = afterTwoDays + (3L * dayMs) - 1L
            )
        )
        val secondShowAt = afterTwoDays + (3L * dayMs)
        assertTrue(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 10,
                totalPagesVisited = 50,
                firstSeenAtMs = firstSeen,
                lastShownAtMs = afterTwoDays,
                shownCount = 1,
                nowMs = secondShowAt
            )
        )
        // After 2nd show: hidden for 5 full days
        assertFalse(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 10,
                totalPagesVisited = 50,
                firstSeenAtMs = firstSeen,
                lastShownAtMs = secondShowAt,
                shownCount = 2,
                nowMs = secondShowAt + (5L * dayMs) - 1L
            )
        )
        assertTrue(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 10,
                totalPagesVisited = 50,
                firstSeenAtMs = firstSeen,
                lastShownAtMs = secondShowAt,
                shownCount = 2,
                nowMs = secondShowAt + (5L * dayMs)
            )
        )
        // Clock rollback or missing firstSeen fails closed
        assertFalse(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 10,
                totalPagesVisited = 50,
                firstSeenAtMs = 0L,
                nowMs = afterTwoDays
            )
        )
        assertFalse(
            com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 10,
                totalPagesVisited = 50,
                firstSeenAtMs = firstSeen,
                lastShownAtMs = secondShowAt,
                shownCount = 2,
                nowMs = secondShowAt - 10_000L
            )
        )
    }

    @Test
    fun homeScreenShortcutHelperValidatesUrlsAndProducesStableIds() {
        assertTrue(com.fevro.browser.engine.HomeScreenShortcutHelper.isSafeWebUrl("https://example.com"))
        assertTrue(com.fevro.browser.engine.HomeScreenShortcutHelper.isSafeWebUrl("http://example.com/news"))
        assertFalse(com.fevro.browser.engine.HomeScreenShortcutHelper.isSafeWebUrl("javascript:alert(1)"))
        assertFalse(com.fevro.browser.engine.HomeScreenShortcutHelper.isSafeWebUrl("file:///etc/passwd"))
        assertEquals(
            com.fevro.browser.engine.HomeScreenShortcutHelper.buildShortcutId("https://example.com"),
            com.fevro.browser.engine.HomeScreenShortcutHelper.buildShortcutId("https://example.com")
        )
    }

    @Test
    fun parseCookieHeaderHandlesMultiplePairsAndMalformedEntries() {
        val parsed = com.fevro.browser.engine.WebViewSessionManager.parseCookieHeader(
            "session=abc=123; theme=dark; broken; empty=; =novalue"
        )
        assertEquals(3, parsed.size)
        assertEquals("session", parsed[0].name)
        assertEquals("abc=123", parsed[0].value)
        assertEquals("theme", parsed[1].name)
        assertEquals("dark", parsed[1].value)
        assertEquals("empty", parsed[2].name)
        assertEquals("", parsed[2].value)
    }

    @Test
    fun autofillStructureParserRequiresHttpsAndDetectsFields() {
        val httpsForm = com.fevro.browser.autofill.AutofillStructureParser.ParsedForm(
            webDomain = "example.com",
            webScheme = "https",
            usernameId = null,
            passwordId = null
        )
        assertTrue(httpsForm.hasSecureWebDomain)
        val httpForm = com.fevro.browser.autofill.AutofillStructureParser.ParsedForm(
            webDomain = "example.com",
            webScheme = "http",
            usernameId = null,
            passwordId = null
        )
        assertFalse(httpForm.hasSecureWebDomain)
        val missingSchemeForm = com.fevro.browser.autofill.AutofillStructureParser.ParsedForm(
            webDomain = "example.com",
            webScheme = null,
            usernameId = null,
            passwordId = null
        )
        assertFalse(missingSchemeForm.hasSecureWebDomain)
        assertTrue(
            com.fevro.browser.autofill.AutofillStructureParser.isLikelyPasswordField(
                hints = arrayOf("password"),
                inputType = 0,
                hintText = null
            )
        )
        assertTrue(
            com.fevro.browser.autofill.AutofillStructureParser.isLikelyUsernameField(
                hints = null,
                inputType = 0,
                hintText = "Email address"
            )
        )
    }

    @Test
    fun validateAutofillDomainRejectsMalformedAndNormalizesValidDomains() {
        assertEquals(
            "example.com",
            com.fevro.browser.autofill.AutofillStructureParser.validateAutofillDomain("  EXAMPLE.COM.  ")
        )
        assertEquals(
            "accounts.google.com",
            com.fevro.browser.autofill.AutofillStructureParser.validateAutofillDomain("accounts.google.com")
        )
        assertNull(com.fevro.browser.autofill.AutofillStructureParser.validateAutofillDomain("user@example.com"))
        assertNull(com.fevro.browser.autofill.AutofillStructureParser.validateAutofillDomain("example.com:8443"))
        assertNull(com.fevro.browser.autofill.AutofillStructureParser.validateAutofillDomain("example.com/login"))
        assertNull(com.fevro.browser.autofill.AutofillStructureParser.validateAutofillDomain("localhost"))
        assertNull(com.fevro.browser.autofill.AutofillStructureParser.validateAutofillDomain("   "))
    }

    @Test
    fun vaultLockPolicyRespectsThirtySecondGraceWindowAndClockRollbacks() {
        assertFalse(
            com.fevro.browser.ui.screens.VaultLockPolicy.shouldRelockOnResume(
                backgroundedElapsedMs = null,
                nowElapsedMs = 50_000L
            )
        )
        assertFalse(
            com.fevro.browser.ui.screens.VaultLockPolicy.shouldRelockOnResume(
                backgroundedElapsedMs = 10_000L,
                nowElapsedMs = 39_999L
            )
        )
        assertTrue(
            com.fevro.browser.ui.screens.VaultLockPolicy.shouldRelockOnResume(
                backgroundedElapsedMs = 10_000L,
                nowElapsedMs = 40_000L
            )
        )
        assertTrue(
            com.fevro.browser.ui.screens.VaultLockPolicy.shouldRelockOnResume(
                backgroundedElapsedMs = 50_000L,
                nowElapsedMs = 10_000L
            )
        )
    }

    @Test
    fun lowRamPolicyScalesBudgetsForBudgetMidAndHighRamDevices() {
        val twoGb = 2_000_000_000L
        val fourGb = 4_294_967_296L
        val eightGb = 8_589_934_592L
        assertTrue(com.fevro.browser.engine.LowRamPolicy.isLowRamTier(isLowRamDevice = false, totalMemBytes = twoGb))
        assertTrue(com.fevro.browser.engine.LowRamPolicy.isLowRamTier(isLowRamDevice = true, totalMemBytes = eightGb))
        assertFalse(com.fevro.browser.engine.LowRamPolicy.isLowRamTier(isLowRamDevice = false, totalMemBytes = eightGb))
        assertEquals(2, com.fevro.browser.engine.LowRamPolicy.maxResidentWebViews(false, twoGb))
        assertEquals(4, com.fevro.browser.engine.LowRamPolicy.maxResidentWebViews(false, fourGb))
        assertEquals(6, com.fevro.browser.engine.LowRamPolicy.maxResidentWebViews(false, eightGb))
        assertEquals(6 * 1024, com.fevro.browser.engine.LowRamPolicy.pdfCacheKb(true, twoGb))
        assertEquals(16 * 1024, com.fevro.browser.engine.LowRamPolicy.pdfCacheKb(false, eightGb))
        assertEquals(
            1,
            com.fevro.browser.engine.LowRamPolicy.maxResidentOnTrim(
                android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL,
                baseMax = 6
            )
        )
    }

    @Test
    fun analyticsErrorCategorizerAndBucketCountArePrivacySafe() {
        assertEquals("offline", com.fevro.browser.data.AppAnalyticsTracker.categorizeLoadError(-2, "net::ERR_NAME_NOT_RESOLVED", true))
        assertEquals("ssl", com.fevro.browser.data.AppAnalyticsTracker.categorizeLoadError(-11, "SSL handshake failed", false))
        assertEquals("dns", com.fevro.browser.data.AppAnalyticsTracker.categorizeLoadError(-2, "net::ERR_NAME_NOT_RESOLVED", false))
        assertEquals("timeout", com.fevro.browser.data.AppAnalyticsTracker.categorizeLoadError(-8, "Connection timed out", false))
        assertEquals("other", com.fevro.browser.data.AppAnalyticsTracker.categorizeLoadError(0, "unknown", false))
        assertEquals("0", com.fevro.browser.data.AppAnalyticsTracker.bucketCount(0))
        assertEquals("1_3", com.fevro.browser.data.AppAnalyticsTracker.bucketCount(3))
        assertEquals("4_10", com.fevro.browser.data.AppAnalyticsTracker.bucketCount(7))
        assertEquals("11_plus", com.fevro.browser.data.AppAnalyticsTracker.bucketCount(25))
    }

    @Test
    fun quickSwitchSearchEnginesAlwaysReturnsGoogleDuckDuckGoBing() {
        val resolvedFromEmpty = com.fevro.browser.viewmodel.QuickSwitchSearchEngines.resolve(emptyList())
        assertEquals(listOf("google", "duckduckgo", "bing"), resolvedFromEmpty.map { it.id })
        assertEquals(listOf("Google", "DuckDuckGo", "Bing"), resolvedFromEmpty.map { it.name })

        val customList = listOf(
            com.fevro.browser.viewmodel.SearchEngine("bing", "Bing Custom", "https://www.bing.com/search?q={query}", false),
            com.fevro.browser.viewmodel.SearchEngine("brave", "Brave", "https://search.brave.com/search?q={query}", false)
        )
        val resolvedFromPartial = com.fevro.browser.viewmodel.QuickSwitchSearchEngines.resolve(customList)
        assertEquals(listOf("google", "duckduckgo", "bing"), resolvedFromPartial.map { it.id })
        assertEquals("Bing Custom", resolvedFromPartial[2].name)
    }

    @Test
    fun localNewsEditionAndBlendWorkCorrectly() {
        val indiaEdition = com.fevro.browser.engine.NewsFeedService.resolveLocalEdition(
            countryHint = "in",
            locale = java.util.Locale("en", "IN")
        )
        assertEquals("IN", indiaEdition.countryCode)
        assertEquals("https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en", indiaEdition.feedUrlFor(com.fevro.browser.engine.NewsCategory.TOP_STORIES))
        assertEquals("https://news.google.com/rss/headlines/section/topic/BUSINESS?hl=en-IN&gl=IN&ceid=IN:en", indiaEdition.feedUrlFor(com.fevro.browser.engine.NewsCategory.BUSINESS))

        val fallbackEdition = com.fevro.browser.engine.NewsFeedService.resolveLocalEdition(
            countryHint = "",
            locale = java.util.Locale("en", "")
        )
        assertEquals("US", fallbackEdition.countryCode)

        val local = listOf(
            com.fevro.browser.engine.NewsArticle("l1", "Local One", "", "https://local/1", "Local A", null, 300L, com.fevro.browser.engine.NewsCategory.TOP_STORIES),
            com.fevro.browser.engine.NewsArticle("l2", "Local Two", "", "https://local/2", "Local B", "https://img/l2.jpg", 200L, com.fevro.browser.engine.NewsCategory.TOP_STORIES),
            com.fevro.browser.engine.NewsArticle("l3", "Local Three", "", "https://local/3", "Local C", null, 100L, com.fevro.browser.engine.NewsCategory.TOP_STORIES)
        )
        val intl = listOf(
            com.fevro.browser.engine.NewsArticle("i1", "World One", "", "https://intl/1", "BBC World", "https://img/i1.jpg", 250L, com.fevro.browser.engine.NewsCategory.TOP_STORIES),
            com.fevro.browser.engine.NewsArticle("i2", "Local One", "", "https://intl/dup", "BBC World", null, 240L, com.fevro.browser.engine.NewsCategory.TOP_STORIES)
        )
        val blended = com.fevro.browser.engine.NewsFeedService.blendLocalAndInternational(local, intl, maxItems = 10)
        assertEquals(4, blended.size)
        // Local article with thumbnail promoted to hero index 0 for Magazine layout
        assertEquals("l2", blended[0].id)
        // International article still interleaved in the mix
        assertTrue(blended.any { it.id == "i1" })
    }

    @Test
    fun shouldIgnoreMainFrameLoadErrorFiltersAbortedAndStaleErrors() {
        assertTrue(
            BrowserEngineGuards.shouldIgnoreMainFrameLoadError(
                errorCode = -1,
                description = "net::ERR_ABORTED",
                failingUrl = "https://example.com/page",
                activeUrl = "https://example.com/page"
            )
        )
        assertTrue(
            BrowserEngineGuards.shouldIgnoreMainFrameLoadError(
                errorCode = -10,
                description = "net::ERR_UNKNOWN_URL_SCHEME",
                failingUrl = "upi://pay?pa=test",
                activeUrl = "https://example.com"
            )
        )
        assertTrue(
            BrowserEngineGuards.shouldIgnoreMainFrameLoadError(
                errorCode = -6,
                description = "net::ERR_CONNECTION_REFUSED",
                failingUrl = "https://old-site.com/a",
                activeUrl = "https://new-site.com/b"
            )
        )
        // Same-host redirect failure must still be surfaced
        assertFalse(
            BrowserEngineGuards.shouldIgnoreMainFrameLoadError(
                errorCode = -6,
                description = "net::ERR_CONNECTION_REFUSED",
                failingUrl = "https://example.com/login",
                activeUrl = "https://www.example.com/"
            )
        )
        assertFalse(
            BrowserEngineGuards.shouldIgnoreMainFrameLoadError(
                errorCode = -2,
                description = "net::ERR_NAME_NOT_RESOLVED",
                failingUrl = "https://does-not-exist.invalid/",
                activeUrl = "https://does-not-exist.invalid/"
            )
        )
    }

    @Test
    fun isAutoHttpFallbackErrorMatchesRecoverableErrorsOnly() {
        assertTrue(BrowserEngineGuards.isAutoHttpFallbackError(-6, "net::ERR_CONNECTION_REFUSED"))
        assertTrue(BrowserEngineGuards.isAutoHttpFallbackError(-8, "net::ERR_CONNECTION_TIMED_OUT"))
        assertTrue(BrowserEngineGuards.isAutoHttpFallbackError(-9, "net::ERR_TOO_MANY_REDIRECTS"))
        assertTrue(BrowserEngineGuards.isAutoHttpFallbackError(-11, "net::ERR_SSL_PROTOCOL_ERROR"))
        assertTrue(BrowserEngineGuards.isAutoHttpFallbackError(0, "net::ERR_CERT_AUTHORITY_INVALID"))
        assertFalse(BrowserEngineGuards.isAutoHttpFallbackError(-2, "net::ERR_NAME_NOT_RESOLVED"))
        assertFalse(BrowserEngineGuards.isAutoHttpFallbackError(-6, "net::ERR_INTERNET_DISCONNECTED"))
        assertFalse(BrowserEngineGuards.isAutoHttpFallbackError(-6, "net::ERR_NETWORK_CHANGED"))
        assertFalse(BrowserEngineGuards.isAutoHttpFallbackError(-6, "net::ERR_ADDRESS_UNREACHABLE"))
    }
}
