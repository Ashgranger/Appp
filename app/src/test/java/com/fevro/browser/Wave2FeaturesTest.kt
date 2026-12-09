package com.fevro.browser

import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.ToolbarShortcutAction
import com.fevro.browser.data.UserScriptRule
import com.fevro.browser.data.UserScriptStore
import com.fevro.browser.data.UserScriptType
import com.fevro.browser.util.QrCodeGenerator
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
class Wave2FeaturesTest {

    @Test
    fun `userscript host matcher handles wildcard, exact, www, subdomain, and comma lists`() {
        assertTrue(UserScriptStore.matchesHost("*", "example.com"))
        assertTrue(UserScriptStore.matchesHost("example.com", "example.com"))
        assertTrue(UserScriptStore.matchesHost("example.com", "www.example.com"))
        assertTrue(UserScriptStore.matchesHost("www.example.com", "example.com"))
        assertTrue(UserScriptStore.matchesHost("*.wikipedia.org", "en.wikipedia.org"))
        assertTrue(UserScriptStore.matchesHost("*.wikipedia.org", "wikipedia.org"))
        assertTrue(UserScriptStore.matchesHost("github.com, *.mozilla.org", "developer.mozilla.org"))
        assertFalse(UserScriptStore.matchesHost("*.example.com", "notexample.com"))
        assertFalse(UserScriptStore.matchesHost("github.com", "gitlab.com"))
        assertFalse(UserScriptStore.matchesHost("*", ""))
    }

    @Test
    fun `userscript injection script builder and json round-trip work reliably`() {
        val rules = listOf(
            UserScriptRule(
                id = "r1",
                name = "Dark Scrollbar",
                hostPattern = "example.com",
                type = UserScriptType.CSS,
                code = "body { background: #111 !important; }",
                enabled = true
            ),
            UserScriptRule(
                id = "r2",
                name = "Disabled Script",
                hostPattern = "*",
                type = UserScriptType.JS,
                code = "window.__neverRun = true;",
                enabled = false
            ),
            UserScriptRule(
                id = "r3",
                name = "Tag Document",
                hostPattern = "*.example.com",
                type = UserScriptType.JS,
                code = "document.documentElement.dataset.fevro='1';",
                enabled = true
            )
        )

        val script = UserScriptStore.buildInjectionScript(rules, "www.example.com")
        assertNotNull(script)
        assertTrue(script!!.contains("__fevro_user_css"))
        assertTrue(script.contains("background: #111"))
        assertTrue(script.contains("dataset.fevro"))
        assertFalse(script.contains("__neverRun"))

        assertNull(UserScriptStore.buildInjectionScript(rules, "other.org"))

        val json = UserScriptStore.serializeRulesJson(rules)
        val parsed = UserScriptStore.parseRulesJson(json)
        assertNotNull(parsed)
        assertEquals(3, parsed!!.size)
        assertEquals("r1", parsed[0].id)
        assertEquals(UserScriptType.CSS, parsed[0].type)
        assertEquals("r3", parsed[2].id)
        assertEquals(UserScriptType.JS, parsed[2].type)
        assertFalse(parsed[1].enabled)
    }

    @Test
    fun `qr code generator builds valid matrices and rejects empty or oversized input`() {
        val shortQr = QrCodeGenerator.encode("https://fevro.app")
        assertNotNull(shortQr)
        assertEquals(1, shortQr!!.version)
        assertEquals(21, shortQr.size)
        // Top-left 7x7 finder outer ring and center dark module
        assertTrue(shortQr.get(0, 0))
        assertTrue(shortQr.get(6, 0))
        assertTrue(shortQr.get(0, 6))
        assertTrue(shortQr.get(3, 3))
        // Mandatory dark module at (8, 4*version + 9)
        assertTrue(shortQr.get(8, 4 * shortQr.version + 9))

        val longUrl = "https://developer.android.com/jetpack/compose/documentation/overview?query=" + "a".repeat(120)
        val longQr = QrCodeGenerator.encode(longUrl)
        assertNotNull(longQr)
        assertTrue(longQr!!.version > 1)
        assertEquals(longQr.version * 4 + 17, longQr.size)
        assertTrue(longQr.get(8, 4 * longQr.version + 9))

        assertNull(QrCodeGenerator.encode(""))
        assertNull(QrCodeGenerator.encode("https://example.com/" + "x".repeat(420)))
    }

    @Test
    fun `settings backup round-trip preserves wave 2 preferences`() {
        val original = BrowserPreferencesState(
            quickScrollButtonsEnabled = true,
            volumeKeyScrollEnabled = true,
            blockIncognitoScreenshots = false,
            toolbarQuickAction1 = ToolbarShortcutAction.QR_SHARE,
            toolbarQuickAction2 = ToolbarShortcutAction.SCREENSHOT
        )
        val json = SettingsBackupHelper.exportToJson(original)
        val restored = SettingsBackupHelper.importFromJson(json, BrowserPreferencesState())

        assertNotNull(restored)
        assertTrue(restored!!.quickScrollButtonsEnabled)
        assertTrue(restored.volumeKeyScrollEnabled)
        assertFalse(restored.blockIncognitoScreenshots)
        assertEquals(ToolbarShortcutAction.QR_SHARE, restored.toolbarQuickAction1)
        assertEquals(ToolbarShortcutAction.SCREENSHOT, restored.toolbarQuickAction2)
    }
}
