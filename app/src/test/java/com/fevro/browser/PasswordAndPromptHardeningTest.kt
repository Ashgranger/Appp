package com.fevro.browser

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.fevro.browser.data.EncryptedPasswordStore
import com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PasswordAndPromptHardeningTest {

    private lateinit var context: Context
    private lateinit var store: EncryptedPasswordStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val testPrefs = context.getSharedPreferences("test_vault_hardening", Context.MODE_PRIVATE)
        testPrefs.edit().clear().commit()
        store = EncryptedPasswordStore(context, testPrefs)
    }

    @Test
    fun defaultBrowserPrompt_hiddenAtStartAndShownLater() {
        val firstSeen = 1_000_000L
        val afterTwoDays = firstSeen + DefaultBrowserPromptPolicy.INITIAL_DELAY_MS

        assertFalse(
            DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = false,
                isIncognito = false,
                totalSessions = 10,
                totalPagesVisited = 20,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        assertFalse(
            DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 1,
                totalPagesVisited = 2,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        assertFalse(
            DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 3,
                totalPagesVisited = 0,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        assertFalse(
            DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 1,
                totalPagesVisited = 5,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        assertFalse(
            DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 5,
                totalPagesVisited = 20,
                firstSeenAtMs = firstSeen,
                nowMs = firstSeen + DefaultBrowserPromptPolicy.DAY_MS
            )
        )
        assertTrue(
            DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 5,
                totalPagesVisited = 20,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        assertFalse(
            DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = true,
                totalSessions = 5,
                totalPagesVisited = 20,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        assertFalse(
            DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = false,
                promptDismissed = true,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 5,
                totalPagesVisited = 20,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
        assertFalse(
            DefaultBrowserPromptPolicy.shouldShow(
                isDefaultBrowser = true,
                promptDismissed = false,
                hasCompletedOnboarding = true,
                isIncognito = false,
                totalSessions = 5,
                totalPagesVisited = 20,
                firstSeenAtMs = firstSeen,
                nowMs = afterTwoDays
            )
        )
    }

    @Test
    fun safeOriginUrl_blocksDangerousSchemes() {
        assertTrue(EncryptedPasswordStore.isSafeOriginUrl("https://example.com/login"))
        assertTrue(EncryptedPasswordStore.isSafeOriginUrl("http://localhost:8080/signin"))
        assertFalse(EncryptedPasswordStore.isSafeOriginUrl("javascript:alert(1)"))
        assertFalse(EncryptedPasswordStore.isSafeOriginUrl("file:///etc/passwd"))
        assertFalse(EncryptedPasswordStore.isSafeOriginUrl("data:text/html,hi"))
        assertFalse(EncryptedPasswordStore.isSafeOriginUrl("content://com.example/doc"))
        assertFalse(EncryptedPasswordStore.isSafeOriginUrl("about:blank"))
    }

    @Test
    fun upsertCredential_enforcesHardeningAndPreservesWhitespace() {
        val rejectedScheme = store.upsertCredential(
            hostOrUrl = "example.com",
            originUrl = "javascript:alert(1)",
            username = "user",
            password = "Strong!Password1"
        )
        assertNull(rejectedScheme)

        val oversized = "a".repeat(EncryptedPasswordStore.MAX_PASSWORD_LENGTH + 1)
        val rejectedSize = store.upsertCredential(
            hostOrUrl = "example.com",
            originUrl = "https://example.com",
            username = "user",
            password = oversized
        )
        assertNull(rejectedSize)

        val withSpaces = "  My Passphrase! 9  "
        val saved = store.upsertCredential(
            hostOrUrl = "example.com",
            originUrl = "https://example.com/login",
            username = " alice@example.com ",
            password = withSpaces
        )
        assertNotNull(saved)
        assertEquals("alice@example.com", saved?.username)
        assertEquals(withSpaces, saved?.password)
        assertTrue(store.hasExactCredential("https://example.com", "alice@example.com", withSpaces))
        assertFalse(store.hasExactCredential("https://example.com", "alice@example.com", withSpaces.trim()))
    }

    @Test
    fun passwordStrengthAndGenerator_workCorrectly() {
        assertTrue(EncryptedPasswordStore.isWeakPassword("12345"))
        assertTrue(EncryptedPasswordStore.isWeakPassword("abcdefg"))
        assertFalse(EncryptedPasswordStore.isWeakPassword("Str0ng!Pass#2026"))
        assertEquals(4, EncryptedPasswordStore.passwordStrengthScore("Str0ng!Pass#2026"))

        val generated = EncryptedPasswordStore.generateStrongPassword(length = 20)
        assertEquals(20, generated.length)
        assertFalse(EncryptedPasswordStore.isWeakPassword(generated))
    }
}
