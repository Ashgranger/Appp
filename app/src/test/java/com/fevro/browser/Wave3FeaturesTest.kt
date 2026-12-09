package com.fevro.browser

import com.fevro.browser.data.WebArchiveItem
import com.fevro.browser.data.WebArchiveStore
import com.fevro.browser.engine.ElementZapperScripts
import com.fevro.browser.engine.ExtractedMediaKind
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
class Wave3FeaturesTest {

    @Test
    fun `element zapper sanitizes css selectors and builds permanent block rule`() {
        assertEquals("#cookie-banner", ElementZapperScripts.sanitizeCssSelector(" #cookie-banner "))
        assertEquals("div.promo > aside", ElementZapperScripts.sanitizeCssSelector("div.promo > aside"))

        // Reject broad/destructive or injected selectors
        assertNull(ElementZapperScripts.sanitizeCssSelector("body"))
        assertNull(ElementZapperScripts.sanitizeCssSelector("html"))
        assertNull(ElementZapperScripts.sanitizeCssSelector("*"))
        assertNull(ElementZapperScripts.sanitizeCssSelector("div { color: red }"))
        assertNull(ElementZapperScripts.sanitizeCssSelector("@import url(bad)"))
        assertNull(ElementZapperScripts.sanitizeCssSelector("div; display:none"))

        val css = ElementZapperScripts.buildPermanentBlockCss("#sticky-ad")
        assertNotNull(css)
        assertTrue(css!!.startsWith("#sticky-ad"))
        assertTrue(css.contains("display: none !important"))
    }

    @Test
    fun `media playback speed formatting and preset cycling behave predictably`() {
        assertEquals("1x", ElementZapperScripts.formatSpeedLabel(1.0f))
        assertEquals("1.25x", ElementZapperScripts.formatSpeedLabel(1.25f))
        assertEquals("1.5x", ElementZapperScripts.formatSpeedLabel(1.5f))
        assertEquals("2x", ElementZapperScripts.formatSpeedLabel(2.0f))
        assertEquals("0.5x", ElementZapperScripts.formatSpeedLabel(0.5f))

        assertEquals(1.25f, ElementZapperScripts.nextSpeedPreset(1.0f), 0.001f)
        assertEquals(0.5f, ElementZapperScripts.nextSpeedPreset(3.0f), 0.001f)

        val rateJs = ElementZapperScripts.buildPlaybackRateJs(1.5f)
        assertTrue(rateJs.contains("1.50"))
        assertTrue(rateJs.contains("playbackRate"))

        val seekJs = ElementZapperScripts.buildSeekDeltaJs(-10)
        assertTrue(seekJs.contains("-10"))
    }

    @Test
    fun `page media extractor parses json safely, deduplicates, and rejects non-http urls`() {
        val raw = """
            "[{\"url\":\"https://cdn.example.com/hero.jpg\",\"kind\":\"IMAGE\",\"w\":1200,\"h\":800,\"label\":\"Hero\"},
              {\"url\":\"https://cdn.example.com/hero.jpg\",\"kind\":\"IMAGE\",\"w\":1200,\"h\":800,\"label\":\"Dup\"},
              {\"url\":\"javascript:alert(1)\",\"kind\":\"IMAGE\",\"w\":100,\"h\":100,\"label\":\"Bad\"},
              {\"url\":\"https://cdn.example.com/clip.mp4\",\"kind\":\"VIDEO\",\"w\":1920,\"h\":1080,\"label\":\"Clip\"}]"
        """.trimIndent().replace("\n", "")

        val parsed = ElementZapperScripts.parseExtractedMediaJson(raw)
        assertEquals(2, parsed.size)
        assertEquals(ExtractedMediaKind.IMAGE, parsed[0].kind)
        assertEquals(1200, parsed[0].width)
        assertEquals(ExtractedMediaKind.VIDEO, parsed[1].kind)
        assertEquals("https://cdn.example.com/clip.mp4", parsed[1].url)

        assertTrue(ElementZapperScripts.parseExtractedMediaJson("null").isEmpty())
    }

    @Test
    fun `web archive store sanitizes filenames and round-trips json index safely`() {
        val name = WebArchiveStore.buildSafeArchiveFileName("Hello / World: Test?!", 123456L)
        assertTrue(name.endsWith(".mht"))
        assertFalse(name.contains('/'))
        assertFalse(name.contains(".."))

        assertEquals("512 B", WebArchiveStore.formatArchiveSize(512L))
        assertEquals("24 KB", WebArchiveStore.formatArchiveSize(24 * 1024L))
        assertEquals("2.5 MB", WebArchiveStore.formatArchiveSize((2.5 * 1024 * 1024).toLong()))

        val items = listOf(
            WebArchiveItem(
                id = "a1",
                title = "Kotlin Docs",
                url = "https://kotlinlang.org",
                host = "kotlinlang.org",
                fileName = "kotlin_docs_123.mht",
                sizeBytes = 42_000L,
                savedAt = 1_700_000_000_000L
            )
        )
        val json = WebArchiveStore.serializeArchivesJson(items)
        val restored = WebArchiveStore.parseArchivesJson(json)
        assertNotNull(restored)
        assertEquals(1, restored!!.size)
        assertEquals("a1", restored[0].id)
        assertEquals("kotlin_docs_123.mht", restored[0].fileName)

        // Reject path traversal entries in archive JSON
        val badJson = """{"version":1,"archives":[{"id":"bad","fileName":"../evil.mht"}]}"""
        assertTrue(WebArchiveStore.parseArchivesJson(badJson)!!.isEmpty())
    }
}
