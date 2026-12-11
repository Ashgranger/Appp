package com.fevro.browser

import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.BrowserWorkspace
import com.fevro.browser.data.SiteNoteItem
import com.fevro.browser.data.SiteNoteStore
import com.fevro.browser.data.ToolbarShortcutAction
import com.fevro.browser.data.WorkspaceStore
import com.fevro.browser.engine.CommandActionId
import com.fevro.browser.engine.CommandItemCategory
import com.fevro.browser.engine.CommandPaletteEngine
import com.fevro.browser.engine.DevNetworkClassifier
import com.fevro.browser.engine.DevNetworkEntry
import com.fevro.browser.engine.DevNetworkOutcome
import com.fevro.browser.engine.DevNetworkResourceType
import com.fevro.browser.engine.TabMemorySaver
import com.fevro.browser.ui.components.formatAutoScrollSpeed
import com.fevro.browser.viewmodel.TabGroupColor
import com.fevro.browser.viewmodel.TabSession
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class Wave4And5FeaturesTest {

    @Test
    fun `command palette fuzzy scoring ranks exact prefix and subsequence matches properly`() {
        val exact = CommandPaletteEngine.fuzzyScore("Split Screen", "Split Screen")
        val prefix = CommandPaletteEngine.fuzzyScore("Split", "Split Screen")
        val wordPrefix = CommandPaletteEngine.fuzzyScore("Screen", "Split Screen")
        val subseq = CommandPaletteEngine.fuzzyScore("spsc", "Split Screen")
        val noMatch = CommandPaletteEngine.fuzzyScore("zzz", "Split Screen")

        assertEquals(1000, exact)
        assertTrue(exact > prefix)
        assertTrue(prefix > wordPrefix)
        assertTrue(wordPrefix > subseq)
        assertTrue(subseq > 0)
        assertEquals(0, noMatch)
    }

    @Test
    fun `command palette resolves math bangs tabs bookmarks notes and respects live page gate`() {
        val tabs = listOf(
            TabSession(id = "t1", title = "Kotlin Docs", url = "https://kotlinlang.org/docs"),
            TabSession(id = "t2", title = "GitHub Issues", url = "https://github.com/fevro/app", isIncognito = true)
        )
        val bookmarks = listOf(
            BookmarkEntity(id = 1L, title = "MDN Web Docs", url = "https://developer.mozilla.org", folder = "Dev")
        )
        val notes = listOf(
            SiteNoteItem(host = "kotlinlang.org", body = "Check coroutines structured concurrency")
        )

        // Instant math
        val mathResults = CommandPaletteEngine.search(
            query = "24 * 5",
            tabs = tabs,
            activeTabId = "t1",
            isLivePage = true,
            isSplitScreenActive = false,
            bookmarks = bookmarks,
            siteNotes = notes
        )
        assertEquals(CommandItemCategory.INSTANT, mathResults.first().category)
        assertEquals("120", mathResults.first().mathAnswer)

        // Bang shortcut
        val bangResults = CommandPaletteEngine.search(
            query = "!w jetpack compose",
            tabs = tabs,
            activeTabId = "t1",
            isLivePage = true,
            isSplitScreenActive = false,
            bookmarks = bookmarks,
            siteNotes = notes
        )
        assertTrue(bangResults.any { it.category == CommandItemCategory.INSTANT && it.url?.contains("wikipedia") == true })

        // Live-page actions gated when on Start Page
        val startPageActions = CommandPaletteEngine.search(
            query = "Auto-Scroll",
            tabs = tabs,
            activeTabId = "t1",
            isLivePage = false,
            isSplitScreenActive = true,
            bookmarks = bookmarks,
            siteNotes = notes
        )
        assertFalse(startPageActions.any { it.actionId == CommandActionId.AUTO_SCROLL })

        // Split Screen action dynamically toggles label when active
        val splitActiveResults = CommandPaletteEngine.search(
            query = "split",
            tabs = tabs,
            activeTabId = "t1",
            isLivePage = true,
            isSplitScreenActive = true,
            bookmarks = bookmarks,
            siteNotes = notes
        )
        assertEquals("Exit Split Screen", splitActiveResults.first { it.actionId == CommandActionId.TOGGLE_SPLIT_SCREEN }.title)

        // Tab, bookmark, and note discovery
        val noteResults = CommandPaletteEngine.search(
            query = "coroutines",
            tabs = tabs,
            activeTabId = "t1",
            isLivePage = true,
            isSplitScreenActive = false,
            bookmarks = bookmarks,
            siteNotes = notes
        )
        assertTrue(noteResults.any { it.category == CommandItemCategory.SITE_NOTE && it.noteHost == "kotlinlang.org" })

        val bmResults = CommandPaletteEngine.search(
            query = "mdn",
            tabs = tabs,
            activeTabId = "t1",
            isLivePage = true,
            isSplitScreenActive = false,
            bookmarks = bookmarks,
            siteNotes = notes
        )
        assertTrue(bmResults.any { it.category == CommandItemCategory.BOOKMARK && it.url == "https://developer.mozilla.org" })
    }

    @Test
    fun `dev network classifier detects resource types third-party hosts display path and curl`() {
        assertEquals(DevNetworkResourceType.DOCUMENT, DevNetworkClassifier.classifyResourceType("https://example.com/", true))
        assertEquals(DevNetworkResourceType.SCRIPT, DevNetworkClassifier.classifyResourceType("https://cdn.example.com/app.mjs?v=2", false))
        assertEquals(DevNetworkResourceType.STYLESHEET, DevNetworkClassifier.classifyResourceType("https://example.com/main.css", false))
        assertEquals(DevNetworkResourceType.IMAGE, DevNetworkClassifier.classifyResourceType("https://img.example.com/hero.webp", false))
        assertEquals(DevNetworkResourceType.MEDIA, DevNetworkClassifier.classifyResourceType("https://video.example.com/stream.m3u8", false))
        assertEquals(DevNetworkResourceType.FONT, DevNetworkClassifier.classifyResourceType("https://fonts.example.com/inter.woff2", false))
        assertEquals(DevNetworkResourceType.XHR, DevNetworkClassifier.classifyResourceType("https://api.example.com/graphql", false))

        assertFalse(DevNetworkClassifier.isThirdParty("cdn.example.com", "www.example.com"))
        assertTrue(DevNetworkClassifier.isThirdParty("tracker.adnetwork.io", "www.example.com"))
        assertEquals("/v1/feed?page=2", DevNetworkClassifier.extractDisplayPath("https://api.example.com/v1/feed?page=2"))
        assertEquals("/", DevNetworkClassifier.extractDisplayPath("https://example.com"))

        val entry = DevNetworkEntry(
            method = "POST",
            url = "https://api.example.com/v1/items?q=a'b",
            host = "api.example.com",
            path = "/v1/items?q=a'b",
            resourceType = DevNetworkResourceType.XHR,
            outcome = DevNetworkOutcome.ALLOWED,
            isThirdParty = false
        )
        val curl = DevNetworkClassifier.buildCurlCommand(entry)
        assertTrue(curl.startsWith("curl -X POST '"))
        assertTrue(curl.contains("'\\''"))
    }

    @Test
    fun `site note store manages notes highlights deduplication persistence and highlight js`() {
        assertEquals("example.com", SiteNoteItem.normalizeHostKey("https://www.Example.com/docs/intro"))
        assertEquals(SiteNoteItem.GLOBAL_HOST, SiteNoteItem.normalizeHostKey("Start Page"))
        assertEquals(SiteNoteItem.GLOBAL_HOST, SiteNoteItem.normalizeHostKey(""))

        var list = SiteNoteStore.upsertBody(emptyList(), "www.example.com", "Initial scratchpad", nowMs = 100L)
        assertEquals(1, list.size)
        assertEquals("example.com", list.first().host)

        list = SiteNoteStore.addHighlight(list, "example.com", "  Important   quote  ", "https://example.com/a", nowMs = 200L)
        assertEquals("Important quote", list.first().highlights.first().quote)
        list = SiteNoteStore.addHighlight(list, "example.com", "important quote", "https://example.com/a", nowMs = 300L)
        assertEquals(1, list.first().highlights.size)
        assertEquals("important quote", list.first().highlights.first().quote)

        val tempFile = File.createTempFile("site_notes_test", ".json")
        tempFile.deleteOnExit()
        val store = SiteNoteStore(tempFile)
        store.saveNotesSync(list)
        val reloaded = store.loadNotesSync()
        assertEquals(1, reloaded.size)
        assertEquals("Initial scratchpad", reloaded.first().body)
        assertEquals(1, reloaded.first().highlights.size)

        val clipId = reloaded.first().highlights.first().id
        val afterRemoveClip = SiteNoteStore.removeHighlight(reloaded, "example.com", clipId, nowMs = 400L)
        assertTrue(afterRemoveClip.first().highlights.isEmpty())
        assertEquals("Initial scratchpad", afterRemoveClip.first().body)

        val afterDelete = SiteNoteStore.deleteNote(afterRemoveClip, "example.com")
        assertTrue(afterDelete.isEmpty())

        val js = SiteNoteStore.buildHighlightQuoteOnPageJs("Hello \"world\"")
        assertTrue(js.contains("data-fevro-highlight"))
        assertTrue(js.contains("scrollIntoView"))
    }

    @Test
    fun `workspace store protects default workspace and round-trips custom workspaces`() {
        val initial = WorkspaceStore.ensureDefaultPresent(emptyList())
        assertEquals(1, initial.size)
        assertEquals(BrowserWorkspace.DEFAULT_ID, initial.first().id)

        val (withWork, created) = WorkspaceStore.createWorkspace(initial, "Research", TabGroupColor.EMERALD)
        assertNotNull(created)
        assertEquals(2, withWork.size)
        assertEquals("Research", created!!.name)

        val (_, blankRejected) = WorkspaceStore.createWorkspace(withWork, "   ", TabGroupColor.AMBER)
        assertNull(blankRejected)

        val tempFile = File.createTempFile("workspaces_test", ".json")
        tempFile.deleteOnExit()
        val store = WorkspaceStore(tempFile)
        store.saveWorkspacesSync(withWork)
        val reloaded = store.loadWorkspacesSync()
        assertEquals(2, reloaded.size)
        assertTrue(reloaded.any { it.name == "Research" && it.color == TabGroupColor.EMERALD })

        // Default workspace cannot be deleted
        val afterDefaultDelete = WorkspaceStore.deleteWorkspace(reloaded, BrowserWorkspace.DEFAULT_ID)
        assertEquals(2, afterDefaultDelete.size)

        val afterCustomDelete = WorkspaceStore.deleteWorkspace(reloaded, created.id)
        assertEquals(1, afterCustomDelete.size)
        assertEquals(BrowserWorkspace.DEFAULT_ID, afterCustomDelete.first().id)
    }

    @Test
    fun `tab memory saver protects active pinned start page and young tabs and builds auto-scroll js`() {
        val now = 10_000_000L
        val threshold = 15 * 60 * 1000L // 15 min
        val tabs = listOf(
            TabSession(id = "active", url = "https://a.com", lastActiveAt = now - 2 * threshold),
            TabSession(id = "split", url = "https://b.com", lastActiveAt = now - 2 * threshold),
            TabSession(id = "pinned", url = "https://c.com", isPinned = true, lastActiveAt = now - 2 * threshold),
            TabSession(id = "start", url = "", lastActiveAt = now - 2 * threshold),
            TabSession(id = "already_sleep", url = "https://d.com", isSleeping = true, lastActiveAt = now - 2 * threshold),
            TabSession(id = "fresh", url = "https://e.com", lastActiveAt = now - 60_000L),
            TabSession(id = "stale", url = "https://f.com", lastActiveAt = now - threshold - 1_000L)
        )
        val protected = setOf("active", "split")

        val autoEligible = TabMemorySaver.findTabsEligibleForSleep(tabs, protected, threshold, now)
        assertEquals(listOf("stale"), autoEligible.map { it.id })

        val manualEligible = TabMemorySaver.findAllBackgroundTabsToSleep(tabs, protected)
        assertEquals(setOf("fresh", "stale"), manualEligible.map { it.id }.toSet())

        // Speed steps & formatting
        assertEquals(1.5f, TabMemorySaver.nextFasterSpeed(1.0f), 0.001f)
        assertEquals(5.0f, TabMemorySaver.nextFasterSpeed(5.0f), 0.001f)
        assertEquals(0.5f, TabMemorySaver.nextSlowerSpeed(1.0f), 0.001f)
        assertEquals(0.5f, TabMemorySaver.nextSlowerSpeed(0.5f), 0.001f)
        assertEquals("1x", formatAutoScrollSpeed(1.0f))
        assertEquals("1.5x", formatAutoScrollSpeed(1.5f))

        // Auto-scroll script start & stop
        val startJs = TabMemorySaver.buildAutoScrollScript(active = true, speedMultiplier = 2.0f, reverse = true)
        assertTrue(startJs.contains("pxPerSec: 144"))
        assertTrue(startJs.contains("dir: -1"))
        assertTrue(startJs.contains("requestAnimationFrame"))

        val stopJs = TabMemorySaver.buildAutoScrollScript(active = false, speedMultiplier = 2.0f, reverse = false)
        assertTrue(stopJs.contains("cancelAnimationFrame"))
    }

    @Test
    fun `bottom quick actions defaults serialization toggle and reorder work cleanly`() {
        val defaults = ToolbarShortcutAction.DEFAULT_BOTTOM_QUICK_ACTIONS
        assertEquals(ToolbarShortcutAction.BOOKMARKS, defaults[0])
        assertEquals(ToolbarShortcutAction.HISTORY, defaults[1])
        assertEquals(ToolbarShortcutAction.DOWNLOADS, defaults[2])

        val serialized = ToolbarShortcutAction.serializeQuickActions(
            listOf(ToolbarShortcutAction.DOWNLOADS, ToolbarShortcutAction.BOOKMARKS, ToolbarShortcutAction.NONE, ToolbarShortcutAction.DOWNLOADS)
        )
        assertEquals("DOWNLOADS,BOOKMARKS", serialized)
        assertEquals(
            listOf(ToolbarShortcutAction.DOWNLOADS, ToolbarShortcutAction.BOOKMARKS),
            ToolbarShortcutAction.parseQuickActions(serialized)
        )
        assertEquals(defaults, ToolbarShortcutAction.parseQuickActions("INVALID_ACTION,NONE"))

        val toggledOff = ToolbarShortcutAction.toggleQuickAction(
            listOf(ToolbarShortcutAction.BOOKMARKS, ToolbarShortcutAction.HISTORY),
            ToolbarShortcutAction.HISTORY
        )
        assertEquals(listOf(ToolbarShortcutAction.BOOKMARKS), toggledOff)
        // Cannot remove the last remaining quick action
        assertEquals(
            listOf(ToolbarShortcutAction.BOOKMARKS),
            ToolbarShortcutAction.toggleQuickAction(toggledOff, ToolbarShortcutAction.BOOKMARKS)
        )

        val reordered = ToolbarShortcutAction.moveQuickAction(
            listOf(ToolbarShortcutAction.BOOKMARKS, ToolbarShortcutAction.HISTORY, ToolbarShortcutAction.DOWNLOADS),
            ToolbarShortcutAction.DOWNLOADS,
            -1
        )
        assertEquals(
            listOf(ToolbarShortcutAction.BOOKMARKS, ToolbarShortcutAction.DOWNLOADS, ToolbarShortcutAction.HISTORY),
            reordered
        )
    }
}
