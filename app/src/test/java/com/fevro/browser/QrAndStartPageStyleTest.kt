package com.fevro.browser

import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.StartPageStyle
import com.fevro.browser.ui.screens.parseScannedQrPayload
import com.fevro.browser.util.SettingsBackupHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class QrAndStartPageStyleTest {

    @Test
    fun parseHttpsUrlAsSafe() {
        val result = parseScannedQrPayload("https://example.com/path?q=1")
        assertTrue(result.isSafeUrl)
        assertFalse(result.isBlockedScheme)
        assertEquals("https://example.com/path?q=1", result.normalizedUrl)
    }

    @Test
    fun parseBareDomainAsHttpsUrl() {
        val result = parseScannedQrPayload("wikipedia.org/wiki/Kotlin")
        assertTrue(result.isSafeUrl)
        assertEquals("https://wikipedia.org/wiki/Kotlin", result.normalizedUrl)
    }

    @Test
    fun blockDangerousSchemes() {
        for (unsafe in listOf("javascript:alert(1)", "file:///etc/passwd", "intent://foo#Intent;end", "data:text/html,<script>")) {
            val result = parseScannedQrPayload(unsafe)
            assertTrue("Expected blocked scheme for $unsafe", result.isBlockedScheme)
            assertFalse(result.isSafeUrl)
            assertNull(result.normalizedUrl)
        }
    }

    @Test
    fun parsePlainTextForSearch() {
        val result = parseScannedQrPayload("hello world qr code")
        assertFalse(result.isSafeUrl)
        assertFalse(result.isBlockedScheme)
        assertNull(result.normalizedUrl)
    }

    @Test
    fun startPageStyleBackupRoundTrip() {
        val classic = BrowserPreferencesState(startPageStyle = StartPageStyle.CLASSIC)
        val json = SettingsBackupHelper.exportToJson(classic)
        val restored = SettingsBackupHelper.importFromJson(json, BrowserPreferencesState(startPageStyle = StartPageStyle.MODERN))
        assertEquals(StartPageStyle.CLASSIC, restored?.startPageStyle)
    }
}
