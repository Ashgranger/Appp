package com.fevro.browser.engine

import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.SiteNoteItem
import com.fevro.browser.viewmodel.TabSession

enum class CommandItemCategory(val label: String) {
    INSTANT("Instant"),
    ACTION("Action"),
    OPEN_TAB("Tab"),
    BOOKMARK("Bookmark"),
    SITE_NOTE("Note")
}

enum class CommandActionId {
    NEW_TAB,
    NEW_INCOGNITO,
    TOGGLE_SPLIT_SCREEN,
    READER_MODE,
    ELEMENT_ZAPPER,
    PAGE_MEDIA,
    SITE_NOTES,
    CLIP_PAGE_SELECTION,
    DEV_TOOLS,
    SAVE_ARCHIVE,
    FIND_IN_PAGE,
    TOGGLE_EYE_CARE,
    TOGGLE_DESKTOP,
    TOGGLE_MUTE,
    QR_SHARE,
    PAGE_SNAPSHOT,
    DOWNLOADS,
    READING_LIST,
    PASSWORDS,
    USER_SCRIPTS,
    SETTINGS,
    BURN_SESSION,
    AUTO_SCROLL,
    HIBERNATE_IDLE_TABS
}

data class CommandPaletteItem(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val badge: String = "",
    val category: CommandItemCategory,
    val score: Int = 0,
    val actionId: CommandActionId? = null,
    val tabId: String? = null,
    val url: String? = null,
    val noteHost: String? = null,
    val mathAnswer: String? = null
)

object CommandPaletteEngine {

    private data class BuiltInAction(
        val actionId: CommandActionId,
        val title: String,
        val keywords: String,
        val requiresLivePage: Boolean = false
    )

    private val BUILT_IN_ACTIONS = listOf(
        BuiltInAction(CommandActionId.TOGGLE_SPLIT_SCREEN, "Split Screen", "dual pane side by side multi view split"),
        BuiltInAction(CommandActionId.NEW_TAB, "New Tab", "open fresh tab create"),
        BuiltInAction(CommandActionId.NEW_INCOGNITO, "New Incognito Tab", "private browsing secret incognito"),
        BuiltInAction(CommandActionId.SITE_NOTES, "Site Notes", "notes scratchpad highlight quote memo"),
        BuiltInAction(CommandActionId.CLIP_PAGE_SELECTION, "Clip Selection to Notes", "highlight quote copy selection note", requiresLivePage = true),
        BuiltInAction(CommandActionId.ELEMENT_ZAPPER, "Block Element", "zapper hide ad banner css element", requiresLivePage = true),
        BuiltInAction(CommandActionId.PAGE_MEDIA, "Page Media", "extract images video audio gallery download", requiresLivePage = true),
        BuiltInAction(CommandActionId.DEV_TOOLS, "Developer Tools", "console network inspector storage cookies debug", requiresLivePage = true),
        BuiltInAction(CommandActionId.READER_MODE, "Reader Mode", "article clean text tts listen", requiresLivePage = true),
        BuiltInAction(CommandActionId.SAVE_ARCHIVE, "Save Offline (.mht)", "archive snapshot offline page mhtml", requiresLivePage = true),
        BuiltInAction(CommandActionId.FIND_IN_PAGE, "Find in Page", "search text ctrl f", requiresLivePage = true),
        BuiltInAction(CommandActionId.TOGGLE_DESKTOP, "Desktop Site", "request desktop user agent pc", requiresLivePage = true),
        BuiltInAction(CommandActionId.TOGGLE_MUTE, "Mute / Unmute Tab", "audio sound silence volume", requiresLivePage = true),
        BuiltInAction(CommandActionId.TOGGLE_EYE_CARE, "Eye-Care Warmth", "night filter warm amber blue light"),
        BuiltInAction(CommandActionId.QR_SHARE, "QR Code", "share link scan qr", requiresLivePage = true),
        BuiltInAction(CommandActionId.PAGE_SNAPSHOT, "Page Snapshot", "screenshot capture png image", requiresLivePage = true),
        BuiltInAction(CommandActionId.USER_SCRIPTS, "User Scripts & CSS", "inject custom css js tampermonkey"),
        BuiltInAction(CommandActionId.READING_LIST, "Reading List & Saved", "saved pages offline articles bookmarks"),
        BuiltInAction(CommandActionId.DOWNLOADS, "Downloads", "files manager queue"),
        BuiltInAction(CommandActionId.PASSWORDS, "Password Manager", "credentials logins autofill passwords"),
        BuiltInAction(CommandActionId.AUTO_SCROLL, "Auto-Scroll Page", "hands free scroll read manga slow fast", requiresLivePage = true),
        BuiltInAction(CommandActionId.HIBERNATE_IDLE_TABS, "Hibernate Idle Tabs", "memory saver sleep ram free boost"),
        BuiltInAction(CommandActionId.SETTINGS, "Settings", "preferences config shield privacy"),
        BuiltInAction(CommandActionId.BURN_SESSION, "Burn Session", "nuke clear tabs cookies history fire")
    )

    fun search(
        query: String,
        tabs: List<TabSession>,
        activeTabId: String,
        isLivePage: Boolean,
        isSplitScreenActive: Boolean,
        bookmarks: List<BookmarkEntity>,
        siteNotes: List<SiteNoteItem>,
        categoryFilter: CommandItemCategory? = null,
        maxResults: Int = 36
    ): List<CommandPaletteItem> {
        val trimmed = query.trim()
        val results = ArrayList<CommandPaletteItem>(48)

        // 1. Live Instant Math & !Bang evaluation
        if (trimmed.isNotEmpty() && (categoryFilter == null || categoryFilter == CommandItemCategory.INSTANT)) {
            OmniboxMathEvaluator.evaluate(trimmed)?.let { mathAnswer ->
                results += CommandPaletteItem(
                    id = "math:$trimmed",
                    title = "= $mathAnswer",
                    subtitle = trimmed,
                    badge = "Copy",
                    category = CommandItemCategory.INSTANT,
                    score = 10_000,
                    mathAnswer = mathAnswer
                )
            }
            OmniboxBangsEngine.parseBangQuery(trimmed)?.let { bangMatch ->
                results += CommandPaletteItem(
                    id = "bang:$trimmed",
                    title = "${bangMatch.bang.name}: ${bangMatch.cleanQuery.ifBlank { "Home" }}",
                    subtitle = bangMatch.resolvedUrl,
                    badge = "!${bangMatch.bang.trigger}",
                    category = CommandItemCategory.INSTANT,
                    score = 9_500,
                    url = bangMatch.resolvedUrl
                )
            }
        }

        // 2. Built-in Browser Actions
        if (categoryFilter == null || categoryFilter == CommandItemCategory.ACTION) {
            BUILT_IN_ACTIONS.forEachIndexed { index, action ->
                if (action.requiresLivePage && !isLivePage) return@forEachIndexed
                val title = if (action.actionId == CommandActionId.TOGGLE_SPLIT_SCREEN && isSplitScreenActive) {
                    "Exit Split Screen"
                } else {
                    action.title
                }
                val score = if (trimmed.isEmpty()) {
                    500 - index * 5
                } else {
                    maxOf(
                        fuzzyScore(trimmed, title),
                        (fuzzyScore(trimmed, action.keywords) * 0.8f).toInt()
                    )
                }
                if (score > 0) {
                    results += CommandPaletteItem(
                        id = "action:${action.actionId.name}",
                        title = title,
                        category = CommandItemCategory.ACTION,
                        score = score + 100,
                        actionId = action.actionId
                    )
                }
            }
        }

        // 3. Open Tabs
        if (categoryFilter == null || categoryFilter == CommandItemCategory.OPEN_TAB) {
            tabs.filter { !it.isArchived }.forEach { tab ->
                val title = tab.title.ifBlank { tab.displayHost }
                val score = if (trimmed.isEmpty()) {
                    if (tab.id == activeTabId) 0 else 280
                } else {
                    maxOf(
                        fuzzyScore(trimmed, title),
                        fuzzyScore(trimmed, tab.displayHost),
                        (fuzzyScore(trimmed, tab.url) * 0.7f).toInt()
                    )
                }
                if (score > 0) {
                    results += CommandPaletteItem(
                        id = "tab:${tab.id}",
                        title = title,
                        subtitle = tab.displayHost,
                        badge = when {
                            tab.id == activeTabId -> "Active"
                            tab.isIncognito -> "Private"
                            else -> "Tab"
                        },
                        category = CommandItemCategory.OPEN_TAB,
                        score = score + 60,
                        tabId = tab.id
                    )
                }
            }
        }

        // 4. Bookmarks
        if (categoryFilter == null || categoryFilter == CommandItemCategory.BOOKMARK) {
            bookmarks.forEach { bm ->
                val score = if (trimmed.isEmpty()) {
                    if (categoryFilter == CommandItemCategory.BOOKMARK) 200 else 0
                } else {
                    maxOf(
                        fuzzyScore(trimmed, bm.title),
                        (fuzzyScore(trimmed, bm.url) * 0.8f).toInt()
                    )
                }
                if (score > 0) {
                    results += CommandPaletteItem(
                        id = "bm:${bm.id}",
                        title = bm.title.ifBlank { bm.url },
                        subtitle = bm.url,
                        badge = bm.folder.ifBlank { "Bookmark" },
                        category = CommandItemCategory.BOOKMARK,
                        score = score + 40,
                        url = bm.url
                    )
                }
            }
        }

        // 5. Site Notes
        if (categoryFilter == null || categoryFilter == CommandItemCategory.SITE_NOTE) {
            siteNotes.forEach { note ->
                val score = if (trimmed.isEmpty()) {
                    if (categoryFilter == CommandItemCategory.SITE_NOTE) 180 else 0
                } else {
                    maxOf(
                        fuzzyScore(trimmed, note.host),
                        (fuzzyScore(trimmed, note.body) * 0.75f).toInt()
                    )
                }
                if (score > 0) {
                    results += CommandPaletteItem(
                        id = "note:${note.host}",
                        title = if (note.host == SiteNoteItem.GLOBAL_HOST) "Global Notes" else note.host,
                        subtitle = note.previewLine,
                        badge = if (note.highlights.isNotEmpty()) "${note.highlights.size} clips" else "Note",
                        category = CommandItemCategory.SITE_NOTE,
                        score = score + 30,
                        noteHost = note.host
                    )
                }
            }
        }

        return results
            .sortedByDescending { it.score }
            .take(maxResults)
    }

    /**
     * Deterministic fuzzy scorer:
     * - Exact match: 1000
     * - Starts with: 780
     * - Word-boundary prefix match: 640
     * - Substring match: 500
     * - Ordered subsequence match: 120..380 based on compactness & consecutive hits
     */
    fun fuzzyScore(rawQuery: String, rawTarget: String): Int {
        val query = rawQuery.trim().lowercase()
        val target = rawTarget.trim().lowercase()
        if (query.isEmpty() || target.isEmpty()) return 0
        if (target == query) return 1000
        if (target.startsWith(query)) return 780 - (target.length - query.length).coerceAtMost(120)

        val wordIdx = target.indexOf(" $query")
        if (wordIdx >= 0) return 640 - wordIdx.coerceAtMost(80)

        val subIdx = target.indexOf(query)
        if (subIdx >= 0) return 500 - subIdx.coerceAtMost(120)

        // Subsequence fuzzy match
        var qi = 0
        var consecutive = 0
        var bestConsecutive = 0
        var firstMatch = -1
        var lastMatch = -1
        for (ti in target.indices) {
            if (target[ti] == query[qi]) {
                if (firstMatch == -1) firstMatch = ti
                if (lastMatch == ti - 1) {
                    consecutive++
                } else {
                    consecutive = 1
                }
                if (consecutive > bestConsecutive) bestConsecutive = consecutive
                lastMatch = ti
                qi++
                if (qi == query.length) break
            }
        }
        if (qi < query.length) return 0
        val span = (lastMatch - firstMatch + 1).coerceAtLeast(query.length)
        val densityBonus = ((query.length.toFloat() / span.toFloat()) * 180f).toInt()
        val streakBonus = (bestConsecutive * 28).coerceAtMost(140)
        return (100 + densityBonus + streakBonus).coerceIn(100, 420)
    }
}
