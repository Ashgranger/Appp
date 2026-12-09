package com.fevro.browser

import com.fevro.browser.engine.BrowserEngineGuards
import com.fevro.browser.engine.NewsCategory
import com.fevro.browser.engine.NewsFeedService
import com.fevro.browser.engine.RenderingOptimizerScripts
import com.fevro.browser.engine.SiteTrackerRecord
import com.fevro.browser.engine.TrackerCategory
import com.fevro.browser.engine.TrackerDirectory
import com.fevro.browser.util.ImportExportHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream

class BrowserEngineAuditTest {

    @Test
    fun desktopMode_rewritesMobileSubdomainsAndPreservesNonMobileMHosts() {
        assertEquals(
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ&app=desktop",
            BrowserEngineGuards.rewriteUrlForDesktopMode("https://m.youtube.com/watch?v=dQw4w9WgXcQ", desktopEnabled = true)
        )
        assertEquals(
            "https://en.wikipedia.org/wiki/Kotlin",
            BrowserEngineGuards.rewriteUrlForDesktopMode("https://en.m.wikipedia.org/wiki/Kotlin", desktopEnabled = true)
        )
        assertEquals(
            "https://www.facebook.com/profile",
            BrowserEngineGuards.rewriteUrlForDesktopMode("https://m.facebook.com/profile", desktopEnabled = true)
        )
        assertEquals(
            "https://www.imdb.com/title/tt0133093/",
            BrowserEngineGuards.rewriteUrlForDesktopMode("https://m.imdb.com/title/tt0133093/", desktopEnabled = true)
        )
        assertEquals(
            "https://nytimes.com/section/tech",
            BrowserEngineGuards.rewriteUrlForDesktopMode("https://mobile.nytimes.com/section/tech", desktopEnabled = true)
        )
        assertEquals(
            "https://www.bbc.com/news",
            BrowserEngineGuards.rewriteUrlForDesktopMode("https://m.bbc.com/news", desktopEnabled = true)
        )
        // Non-mobile API/CDN m.* hosts must NOT be rewritten
        assertEquals(
            "https://m.stripe.com/6",
            BrowserEngineGuards.rewriteUrlForDesktopMode("https://m.stripe.com/6", desktopEnabled = true)
        )
        assertEquals(
            "https://m.media-amazon.com/images/I/sample.jpg",
            BrowserEngineGuards.rewriteUrlForDesktopMode("https://m.media-amazon.com/images/I/sample.jpg", desktopEnabled = true)
        )
    }

    @Test
    fun desktopMode_toggleOffClearsYouTubeDesktopQueryFlag() {
        assertEquals(
            "https://www.youtube.com/watch?v=abc123",
            BrowserEngineGuards.rewriteUrlForDesktopMode(
                "https://www.youtube.com/watch?v=abc123&app=desktop&persist_app=1",
                desktopEnabled = false
            )
        )
    }

    @Test
    fun userAgent_extractsRealChromiumVersionForDesktopAndMobile() {
        val deviceUa =
            "Mozilla/5.0 (Linux; Android 15; Pixel 9) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/134.0.6998.135 Mobile Safari/537.36"
        val desktopUa = BrowserEngineGuards.buildDesktopUserAgent(deviceUa)
        val mobileUa = BrowserEngineGuards.buildMobileUserAgent(deviceUa)

        assertTrue(desktopUa.contains("X11; Linux x86_64"))
        assertTrue(desktopUa.contains("Chrome/134.0.6998.135"))
        assertFalse(desktopUa.contains("Mobile"))
        assertTrue(mobileUa.contains("Android"))
        assertTrue(mobileUa.contains("Chrome/134.0.6998.135"))
        assertTrue(mobileUa.contains("Mobile"))
    }

    @Test
    fun httpsFirstUpgrade_upgradesPublicHttpAndPreservesLocalLan() {
        assertEquals(
            "https://example.com/news?a=1",
            BrowserEngineGuards.upgradeToHttpsIfEligible("http://example.com/news?a=1", httpsOnlyMode = true)
        )
        assertEquals(
            "http://192.168.1.1/login",
            BrowserEngineGuards.upgradeToHttpsIfEligible("http://192.168.1.1/login", httpsOnlyMode = true)
        )
        assertEquals(
            "http://localhost:8080/api",
            BrowserEngineGuards.upgradeToHttpsIfEligible("http://localhost:8080/api", httpsOnlyMode = true)
        )
        assertEquals(
            "http://example.com/news",
            BrowserEngineGuards.upgradeToHttpsIfEligible("http://example.com/news", httpsOnlyMode = false)
        )
    }

    @Test
    fun securityGuards_blockDangerousSchemesSsrfVariantsAndHttpsDowngrades() {
        assertTrue(BrowserEngineGuards.isBlockedNavigationScheme("javascript"))
        assertTrue(BrowserEngineGuards.isBlockedNavigationScheme("file"))
        assertTrue(BrowserEngineGuards.isBlockedNavigationScheme("content"))
        assertTrue(BrowserEngineGuards.isBlockedNavigationScheme("data"))
        assertFalse(BrowserEngineGuards.isBlockedNavigationScheme("https"))

        assertTrue(BrowserEngineGuards.isBlockedSubresourceScheme("file"))
        assertTrue(BrowserEngineGuards.isBlockedSubresourceScheme("content"))
        assertFalse(BrowserEngineGuards.isBlockedSubresourceScheme("https"))

        assertTrue(BrowserEngineGuards.shouldStripSensitiveHeadersOnRedirect("site-a.com", "cdn.site-b.com"))
        assertTrue(BrowserEngineGuards.shouldStripSensitiveHeadersOnRedirect("site-a.com", "site-a.com", "https", "http"))
        assertFalse(BrowserEngineGuards.shouldStripSensitiveHeadersOnRedirect("site-a.com", "site-a.com", "https", "https"))

        assertTrue(BrowserEngineGuards.isUnsafeRedirectTarget("downloads.example.com", "http", "127.0.0.1"))
        assertTrue(BrowserEngineGuards.isUnsafeRedirectTarget("downloads.example.com", "http", "192.168.0.10"))
        assertTrue(BrowserEngineGuards.isUnsafeRedirectTarget("downloads.example.com", "http", "::ffff:127.0.0.1"))
        assertTrue(BrowserEngineGuards.isUnsafeRedirectTarget("downloads.example.com", "http", "2130706433"))
        assertTrue(BrowserEngineGuards.isUnsafeRedirectTarget("downloads.example.com", "http", "100.64.0.1"))
        assertTrue(BrowserEngineGuards.isUnsafeRedirectTarget("downloads.example.com", "http", "fe80::1"))
        assertTrue(BrowserEngineGuards.isUnsafeRedirectTarget("downloads.example.com", "file", "localhost"))
        // Public HTTPS -> HTTP downgrade must be blocked
        assertTrue(BrowserEngineGuards.isUnsafeRedirectTarget("downloads.example.com", "http", "cdn.example.com", "https"))
        assertFalse(BrowserEngineGuards.isUnsafeRedirectTarget("downloads.example.com", "https", "cdn.example.com", "https"))
    }

    @Test
    fun localHtmlCspWrapper_prependsCspUnconditionallyImmuneToCommentInjection() {
        val raw = "<html><head><title>Doc</title></head><body><img src=\"https://evil.test/p\"></body></html>"
        val wrapped = BrowserEngineGuards.wrapLocalHtmlWithCsp(raw)
        assertTrue(wrapped.contains("Content-Security-Policy"))
        assertTrue(wrapped.contains("default-src 'none'"))
        assertTrue(wrapped.contains("connect-src 'none'"))

        val commentAttack = "<!-- <head> --><script>alert(1)</script><p>Hi</p>"
        val wrappedAttack = BrowserEngineGuards.wrapLocalHtmlWithCsp(commentAttack)
        val cspIndex = wrappedAttack.indexOf("Content-Security-Policy")
        val commentIndex = wrappedAttack.indexOf("<!-- <head> -->")
        assertTrue(cspIndex in 0 until commentIndex)
    }

    @Test
    fun dangerousExecutableDownloads_alwaysRequireConfirmation() {
        assertTrue(BrowserEngineGuards.isDangerousExecutableDownload("installer.apk", "application/octet-stream"))
        assertTrue(BrowserEngineGuards.isDangerousExecutableDownload("file.bin", "application/vnd.android.package-archive"))
        assertTrue(BrowserEngineGuards.isDangerousExecutableDownload("payload.jar", "application/java-archive"))
        assertFalse(BrowserEngineGuards.isDangerousExecutableDownload("report.pdf", "application/pdf"))
    }

    @Test
    fun scripts_includeDesktopViewportNonceOriginCheckAndAvoidInnerText() {
        assertTrue(RenderingOptimizerScripts.DESKTOP_MODE_JS.contains("DESKTOP_WIDTH = 1180"))
        assertTrue(RenderingOptimizerScripts.DESKTOP_MODE_JS.contains("userAgentData"))
        assertFalse(RenderingOptimizerScripts.READER_ARTICLE_DETECT_JS.contains("innerText"))
        val observer = RenderingOptimizerScripts.buildPasswordFormObserverScript("nonce_abc_123")
        assertTrue(observer.contains("window.location.protocol !== 'https:'"))
        assertTrue(observer.contains("nonce_abc_123"))
        assertTrue(observer.contains("isLikelySubmitControl"))
        val autofill = RenderingOptimizerScripts.buildPasswordAutofillScript("u", "p", "https://example.com")
        assertTrue(autofill.contains("window.location.protocol !== 'https:'"))
        assertTrue(autofill.contains("window.location.origin"))
        assertTrue(autofill.contains("currentOrigin !== expectedOrigin"))
    }

    @Test
    fun localHtmlIntentGuard_blocksFileUrisOwnFileProviderAndNonHtmlMimeTypes() {
        val pkg = "com.fevro.browser"
        // Reject file:// completely
        assertFalse(BrowserEngineGuards.isAllowedLocalHtmlIntentUri("file", "", pkg, "text/html"))
        // Reject app's own FileProvider or package authority
        assertFalse(BrowserEngineGuards.isAllowedLocalHtmlIntentUri("content", "$pkg.fileprovider", pkg, "text/html"))
        assertFalse(BrowserEngineGuards.isAllowedLocalHtmlIntentUri("content", pkg, pkg, "text/html"))
        assertFalse(BrowserEngineGuards.isAllowedLocalHtmlIntentUri("content", "$pkg.internal.provider", pkg, "text/html"))
        // Reject empty authority or non-HTML MIME types
        assertFalse(BrowserEngineGuards.isAllowedLocalHtmlIntentUri("content", "", pkg, "text/html"))
        assertFalse(BrowserEngineGuards.isAllowedLocalHtmlIntentUri("content", "com.android.externalstorage.documents", pkg, "application/xml"))
        assertFalse(BrowserEngineGuards.isAllowedLocalHtmlIntentUri("content", "com.android.externalstorage.documents", pkg, null))
        // Allow external content:// providers serving text/html or application/xhtml+xml
        assertTrue(BrowserEngineGuards.isAllowedLocalHtmlIntentUri("content", "com.android.externalstorage.documents", pkg, "text/html; charset=utf-8"))
        assertTrue(BrowserEngineGuards.isAllowedLocalHtmlIntentUri("content", "com.google.android.apps.docs.storage", pkg, "application/xhtml+xml"))
    }

    @Test
    fun webPermissionFilter_grantsOnlyExplicitlyApprovedResources() {
        val video = "android.webkit.resource.VIDEO_CAPTURE"
        val audio = "android.webkit.resource.AUDIO_CAPTURE"
        val drm = "android.webkit.resource.PROTECTED_MEDIA_ID"
        val midi = "android.webkit.resource.MIDI_SYSEX"

        // Only camera allowed -> never grants mic or unprompted MIDI
        val cameraOnly = BrowserEngineGuards.filterApprovedWebPermissions(
            requestedResources = arrayOf(video, audio, midi),
            cameraAllowed = true,
            micAllowed = false,
            isHttpsOrigin = true
        )
        assertEquals(listOf(video), cameraOnly.toList())

        // Protected media (DRM) only granted on HTTPS origins, never HTTP
        val drmHttp = BrowserEngineGuards.filterApprovedWebPermissions(
            requestedResources = arrayOf(drm),
            cameraAllowed = false,
            micAllowed = false,
            isHttpsOrigin = false
        )
        assertTrue(drmHttp.isEmpty())

        val drmHttps = BrowserEngineGuards.filterApprovedWebPermissions(
            requestedResources = arrayOf(drm),
            cameraAllowed = false,
            micAllowed = false,
            isHttpsOrigin = true
        )
        assertEquals(listOf(drm), drmHttps.toList())
    }

    @Test
    fun trackerDirectory_attributesKnownCompaniesSubdomainsAndFallbacks() {
        val ga = TrackerDirectory.attribute("www.google-analytics.com")
        assertEquals("Google", ga.company)
        assertEquals(TrackerCategory.ANALYTICS, ga.category)

        val fb = TrackerDirectory.attribute("connect.facebook.net")
        assertEquals("Meta", fb.company)
        assertEquals(TrackerCategory.SOCIAL, fb.category)

        val clarity = TrackerDirectory.attribute("k.clarity.ms")
        assertEquals("Microsoft", clarity.company)
        assertEquals(TrackerCategory.FINGERPRINTING, clarity.category)

        val hotjar = TrackerDirectory.attribute("script.hotjar.com")
        assertEquals("Hotjar", hotjar.company)
        assertEquals(TrackerCategory.FINGERPRINTING, hotjar.category)

        val fallback = TrackerDirectory.attribute("metrics.acme-corp.io", TrackerCategory.ANALYTICS)
        assertEquals("Acme Corp", fallback.company)
        assertEquals(TrackerCategory.ANALYTICS, fallback.category)
    }

    @Test
    fun trackerDirectory_computesPrivacyGradeAcrossSecurityAndTrackerStates() {
        val clean = TrackerDirectory.computePrivacyGrade(
            isSecure = true,
            isSiteProtected = true,
            records = emptyList()
        )
        assertEquals("A+", clean.letter)
        assertEquals(100, clean.score)

        val httpUnencrypted = TrackerDirectory.computePrivacyGrade(
            isSecure = false,
            isSiteProtected = true,
            records = emptyList()
        )
        assertEquals("B", httpUnencrypted.letter)

        val pausedWithHeavyTrackers = TrackerDirectory.computePrivacyGrade(
            isSecure = true,
            isSiteProtected = false,
            records = listOf(
                SiteTrackerRecord("doubleclick.net", "Google", TrackerCategory.ADVERTISING, "Ad", allowedHits = 5),
                SiteTrackerRecord("clarity.ms", "Microsoft", TrackerCategory.FINGERPRINTING, "Replay", allowedHits = 2),
                SiteTrackerRecord("connect.facebook.net", "Meta", TrackerCategory.SOCIAL, "Social", allowedHits = 3)
            )
        )
        assertTrue(pausedWithHeavyTrackers.letter in setOf("D", "F"))
        assertTrue(pausedWithHeavyTrackers.score < 45)
    }

    @Test
    fun webPermissionAndAuthGuards_enforceHttpsAndSameHostOrigin() {
        val video = "android.webkit.resource.VIDEO_CAPTURE"
        val audio = "android.webkit.resource.AUDIO_CAPTURE"
        // Camera and microphone must NEVER be granted to cleartext HTTP origins
        val httpMedia = BrowserEngineGuards.filterApprovedWebPermissions(
            requestedResources = arrayOf(video, audio),
            cameraAllowed = true,
            micAllowed = true,
            isHttpsOrigin = false
        )
        assertTrue(httpMedia.isEmpty())

        // Geolocation requires an HTTPS origin with a non-empty host
        assertTrue(BrowserEngineGuards.isAllowedGeolocationOrigin("https://maps.example.com"))
        assertFalse(BrowserEngineGuards.isAllowedGeolocationOrigin("http://maps.example.com"))
        assertFalse(BrowserEngineGuards.isAllowedGeolocationOrigin("file:///index.html"))
        assertFalse(BrowserEngineGuards.isAllowedGeolocationOrigin(""))

        // HTTP Basic Auth: allow same-host/subdomain over HTTPS and local LAN, block cross-origin phishing & public HTTP
        assertTrue(BrowserEngineGuards.isAllowedHttpAuthChallenge("https://portal.example.com/login", "portal.example.com"))
        assertTrue(BrowserEngineGuards.isAllowedHttpAuthChallenge("https://app.example.com/dash", "auth.app.example.com"))
        assertTrue(BrowserEngineGuards.isAllowedHttpAuthChallenge("http://192.168.1.1/admin", "192.168.1.1"))
        assertFalse(BrowserEngineGuards.isAllowedHttpAuthChallenge("https://victim.example.com/", "phishing-auth.evil.test"))
        assertFalse(BrowserEngineGuards.isAllowedHttpAuthChallenge("http://public.example.com/login", "public.example.com"))
    }

    @Test
    fun newsFeedParser_blocksDoctypeEntitiesAndPrivateImageUrls() {
        val entityAttackXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <!DOCTYPE rss [<!ENTITY xxe SYSTEM "file:///etc/passwd">]>
            <rss version="2.0"><channel><item><title>&xxe;</title><link>https://news.example.com/1</link></item></channel></rss>
        """.trimIndent()
        assertTrue(NewsFeedService.parseRssXml(entityAttackXml, NewsCategory.TOP_STORIES).isEmpty())

        val privateImgXml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:media="http://search.yahoo.com/mrss/">
              <channel>
                <item>
                  <title>Local Probe</title>
                  <link>https://news.example.com/story-1</link>
                  <media:thumbnail url="http://127.0.0.1:8080/internal.png" />
                  <description>&lt;img src="http://192.168.1.1/router.jpg"&gt;Summary text</description>
                </item>
                <item>
                  <title>Public Story</title>
                  <link>https://news.example.com/story-2</link>
                  <media:thumbnail url="http://cdn.example.com/img.jpg" />
                </item>
              </channel>
            </rss>
        """.trimIndent()
        val parsed = NewsFeedService.parseRssXml(privateImgXml, NewsCategory.TOP_STORIES)
        assertEquals(2, parsed.size)
        assertNull(parsed.first { it.title == "Local Probe" }.imageUrl)
        assertEquals("https://cdn.example.com/img.jpg", parsed.first { it.title == "Public Story" }.imageUrl)
    }

    @Test
    fun importExportHelper_enforcesSizeCapAndRejectsNonWebSchemesInPasswordCsv() {
        val oversized = ByteArrayInputStream(ByteArray(128))
        assertNull(ImportExportHelper.readUtf8Bounded(oversized, maxBytes = 64))

        val withinLimit = ByteArrayInputStream("hello".toByteArray(Charsets.UTF_8))
        assertEquals("hello", ImportExportHelper.readUtf8Bounded(withinLimit, maxBytes = 64))

        val csv = """
            name,url,username,password
            EvilScript,javascript:alert(1),alice,Secret123!
            LocalFile,file:///etc/passwd,bob,Secret456!
            AndroidApp,android://com.example.app,carol,Secret789!
            ValidSite,https://github.com/login,dev@example.com,StrongPass!99
        """.trimIndent()
        val imported = ImportExportHelper.parsePasswordsCsv(csv)
        assertEquals(1, imported.size)
        assertEquals("github.com", imported.first().host)
        assertEquals("dev@example.com", imported.first().username)
    }
}
