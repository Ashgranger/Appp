package com.fevro.browser

import androidx.compose.ui.text.font.FontWeight
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.TabOpenPosition
import com.fevro.browser.data.UserAgentProfile
import com.fevro.browser.engine.BrowserEngineGuards
import com.fevro.browser.engine.OmniboxBangsEngine
import com.fevro.browser.util.BionicTextFormatter
import com.fevro.browser.util.SettingsBackupHelper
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
class Wave1FeaturesTest {

    @Test
    fun `omnibox bangs parse leading, trailing, and bare triggers while bypassing URLs`() {
        val leading = OmniboxBangsEngine.parseBangQuery("!gh jetpack compose")
        assertNotNull(leading)
        assertEquals("gh", leading!!.bang.trigger)
        assertEquals("jetpack compose", leading.cleanQuery)
        assertEquals("https://github.com/search?q=jetpack%20compose", leading.resolvedUrl)

        val trailing = OmniboxBangsEngine.parseBangQuery("kotlin coroutines !w")
        assertNotNull(trailing)
        assertEquals("w", trailing!!.bang.trigger)
        assertEquals("kotlin coroutines", trailing.cleanQuery)
        assertTrue(trailing.resolvedUrl.startsWith("https://en.wikipedia.org/w/index.php?search=kotlin%20coroutines"))

        val bare = OmniboxBangsEngine.parseBangQuery("!yt")
        assertNotNull(bare)
        assertEquals("", bare!!.cleanQuery)
        assertEquals("https://www.youtube.com", bare.resolvedUrl)

        assertNull(OmniboxBangsEngine.parseBangQuery("https://example.com/!g"))
        assertNull(OmniboxBangsEngine.parseBangQuery("!unknownbang query"))

        val suggestions = OmniboxBangsEngine.suggestBangs("!m")
        assertTrue(suggestions.any { it.trigger == "mdn" })
        assertTrue(suggestions.any { it.trigger == "maps" })
    }

    @Test
    fun `settings backup round-trip preserves wave 1 fields and sanitizes unsafe inputs`() {
        val original = BrowserPreferencesState(
            tabOpenPosition = TabOpenPosition.NEXT_TO_CURRENT,
            userAgentProfile = UserAgentProfile.DESKTOP_MACOS,
            customUserAgent = "FevroTest/2.0",
            eyeCareFilterEnabled = true,
            eyeCareWarmthPercent = 45,
            searchBangsEnabled = false,
            readerBionicReadingEnabled = true,
            keepScreenOnInReader = true,
            customHomepageUrl = "https://example.org",
            totalTrackersBlocked = 999L
        )
        val json = SettingsBackupHelper.exportToJson(original)
        val baseline = BrowserPreferencesState(totalTrackersBlocked = 42L)
        val restored = SettingsBackupHelper.importFromJson(json, baseline)

        assertNotNull(restored)
        assertEquals(TabOpenPosition.NEXT_TO_CURRENT, restored!!.tabOpenPosition)
        assertEquals(UserAgentProfile.DESKTOP_MACOS, restored.userAgentProfile)
        assertEquals("FevroTest/2.0", restored.customUserAgent)
        assertTrue(restored.eyeCareFilterEnabled)
        assertEquals(45, restored.eyeCareWarmthPercent)
        assertFalse(restored.searchBangsEnabled)
        assertTrue(restored.readerBionicReadingEnabled)
        assertTrue(restored.keepScreenOnInReader)
        assertEquals("https://example.org", restored.customHomepageUrl)
        // Must preserve local lifetime counter rather than overwriting from backup
        assertEquals(42L, restored.totalTrackersBlocked)

        // Reject malformed & oversized JSON
        assertNull(SettingsBackupHelper.importFromJson("not valid json", baseline))
        assertNull(SettingsBackupHelper.importFromJson("{\"schemaVersion\": 0, \"settings\": {}}", baseline))
        assertNull(SettingsBackupHelper.importFromJson("x".repeat(SettingsBackupHelper.MAX_BACKUP_BYTES + 1), baseline))

        // Reject unsafe schemes in URL settings
        val maliciousJson = """
            {
              "schemaVersion": 1,
              "settings": {
                "customHomepageUrl": "javascript:alert(1)",
                "customDnsUrl": "http://insecure.example/dns-query",
                "eyeCareWarmthPercent": 999
              }
            }
        """.trimIndent()
        val sanitized = SettingsBackupHelper.importFromJson(maliciousJson, baseline)
        assertNotNull(sanitized)
        assertEquals("", sanitized!!.customHomepageUrl)
        assertEquals("", sanitized.customDnsUrl)
        assertEquals(60, sanitized.eyeCareWarmthPercent)
    }

    @Test
    fun `user agent profiles resolve accurately and strip CRLF from custom strings`() {
        val systemUa = "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 Chrome/133.0.0.0 Mobile Safari/537.36"

        val winUa = BrowserEngineGuards.resolveUserAgentForProfile(
            profile = UserAgentProfile.DESKTOP_WINDOWS,
            customUserAgent = "",
            isDesktopMode = false,
            defaultSystemUa = systemUa
        )
        assertTrue(winUa.contains("Windows NT 10.0"))
        assertTrue(winUa.contains("Chrome/133.0.0.0"))

        val macUa = BrowserEngineGuards.resolveUserAgentForProfile(
            profile = UserAgentProfile.DESKTOP_MACOS,
            customUserAgent = "",
            isDesktopMode = false,
            defaultSystemUa = systemUa
        )
        assertTrue(macUa.contains("Macintosh; Intel Mac OS X"))

        val safariUa = BrowserEngineGuards.resolveUserAgentForProfile(
            profile = UserAgentProfile.SAFARI_IPHONE,
            customUserAgent = "",
            isDesktopMode = false,
            defaultSystemUa = systemUa
        )
        assertTrue(safariUa.contains("iPhone"))
        assertTrue(safariUa.contains("Safari/604.1"))

        val customUa = BrowserEngineGuards.resolveUserAgentForProfile(
            profile = UserAgentProfile.CUSTOM,
            customUserAgent = "CustomAgent/1.0\r\nInjected: bad",
            isDesktopMode = false,
            defaultSystemUa = systemUa
        )
        assertFalse(customUa.contains("\r"))
        assertFalse(customUa.contains("\n"))
        assertEquals("CustomAgent/1.0Injected: bad", customUa)

        val emptyCustomFallback = BrowserEngineGuards.resolveUserAgentForProfile(
            profile = UserAgentProfile.CUSTOM,
            customUserAgent = "   ",
            isDesktopMode = false,
            defaultSystemUa = systemUa
        )
        assertTrue(emptyCustomFallback.contains("Mobile Safari/537.36"))
    }

    @Test
    fun `bionic text formatter bolds opening fixation stems only when enabled`() {
        val sample = "Fevro browser reads fast!"
        val disabled = BionicTextFormatter.format(sample, enabled = false)
        assertEquals(sample, disabled.text)
        assertTrue(disabled.spanStyles.isEmpty())

        val enabled = BionicTextFormatter.format(sample, enabled = true)
        assertEquals(sample, enabled.text)
        assertEquals(4, enabled.spanStyles.size)

        // "Fevro" (len 5) -> bolds 2 chars ("Fe")
        assertEquals(0, enabled.spanStyles[0].start)
        assertEquals(2, enabled.spanStyles[0].end)
        assertEquals(FontWeight.Bold, enabled.spanStyles[0].item.fontWeight)

        // "browser" (len 7) -> bolds 3 chars ("bro")
        assertEquals(6, enabled.spanStyles[1].start)
        assertEquals(9, enabled.spanStyles[1].end)
    }
}
