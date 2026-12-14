package com.fevro.browser.engine

import com.fevro.browser.viewmodel.TabSession

/**
 * Pure-Kotlin Smart Tab Sleep (Memory Saver) eligibility engine & Hands-Free Auto-Scroll JS builder.
 */
object TabMemorySaver {

    /** Conservative average WebView renderer footprint saved per suspended tab (MB). */
    const val ESTIMATED_RAM_PER_TAB_MB = 42

    val AUTO_SCROLL_SPEEDS = listOf(0.5f, 1.0f, 1.5f, 2.0f, 3.0f, 5.0f)

    fun nextFasterSpeed(current: Float): Float {
        return AUTO_SCROLL_SPEEDS.firstOrNull { it > current + 0.05f } ?: AUTO_SCROLL_SPEEDS.last()
    }

    fun nextSlowerSpeed(current: Float): Float {
        return AUTO_SCROLL_SPEEDS.lastOrNull { it < current - 0.05f } ?: AUTO_SCROLL_SPEEDS.first()
    }

    /**
     * Returns whether an individual tab is safe to suspend right now without disrupting
     * active browsing, split-screen panes, pinned tabs, active media, or start pages.
     */
    fun canSuspendTab(
        tab: TabSession,
        protectedTabIds: Set<String>
    ): Boolean {
        return !tab.isSleeping &&
            !tab.isPinned &&
            !tab.isStartPage &&
            !tab.isArchived &&
            tab.id !in protectedTabIds
    }

    /**
     * Selects idle tabs safe to hibernate (freeing their WebView RAM):
     * Never hibernates the active tab, visible Split-Screen panes, pinned tabs,
     * active media tabs, start pages, or already-sleeping tabs.
     */
    fun findTabsEligibleForSleep(
        tabs: List<TabSession>,
        protectedTabIds: Set<String>,
        idleThresholdMillis: Long,
        nowMillis: Long = System.currentTimeMillis()
    ): List<TabSession> {
        if (idleThresholdMillis <= 0L || idleThresholdMillis == Long.MAX_VALUE) return emptyList()
        return tabs.filter { tab ->
            canSuspendTab(tab, protectedTabIds) &&
                (nowMillis - tab.lastActiveAt) >= idleThresholdMillis
        }
    }

    /**
     * Manual "Suspend Idle Tabs" selector — hibernates all eligible background tabs regardless of idle age.
     */
    fun findAllBackgroundTabsToSleep(
        tabs: List<TabSession>,
        protectedTabIds: Set<String>
    ): List<TabSession> {
        return tabs.filter { tab -> canSuspendTab(tab, protectedTabIds) }
    }

    /**
     * Selects all eligible non-protected tabs inside a specific tab group to suspend together.
     */
    fun findGroupTabsToSleep(
        tabs: List<TabSession>,
        groupId: String,
        protectedTabIds: Set<String>
    ): List<TabSession> {
        return tabs.filter { tab ->
            tab.groupId == groupId && canSuspendTab(tab, protectedTabIds)
        }
    }

    /**
     * Selects all eligible non-protected tabs inside a workspace (or incognito segment).
     */
    fun findWorkspaceTabsToSleep(
        tabs: List<TabSession>,
        workspaceId: String,
        isIncognito: Boolean,
        protectedTabIds: Set<String>
    ): List<TabSession> {
        return tabs.filter { tab ->
            tab.isIncognito == isIncognito &&
                (isIncognito || tab.workspaceId == workspaceId) &&
                canSuspendTab(tab, protectedTabIds)
        }
    }

    /**
     * Selects all eligible non-protected normal tabs belonging to workspaces other than [activeWorkspaceId].
     */
    fun findOtherWorkspaceTabsToSleep(
        tabs: List<TabSession>,
        activeWorkspaceId: String,
        protectedTabIds: Set<String>
    ): List<TabSession> {
        return tabs.filter { tab ->
            !tab.isIncognito &&
                tab.workspaceId != activeWorkspaceId &&
                canSuspendTab(tab, protectedTabIds)
        }
    }

    /**
     * Estimates memory saved by suspended WebView tabs in megabytes.
     */
    fun estimateSavedMemoryMb(suspendedTabCount: Int): Int {
        return suspendedTabCount.coerceAtLeast(0) * ESTIMATED_RAM_PER_TAB_MB
    }

    /**
     * Builds a smooth, frame-rate independent requestAnimationFrame auto-scroller JS snippet.
     * Passing active = false cleanly cancels any active loop.
     */
    fun buildAutoScrollScript(
        active: Boolean,
        speedMultiplier: Float,
        reverse: Boolean
    ): String {
        if (!active) {
            return """
                (function() {
                    try {
                        if (window.__fevroAutoScrollRaf) {
                            cancelAnimationFrame(window.__fevroAutoScrollRaf);
                            window.__fevroAutoScrollRaf = 0;
                        }
                        window.__fevroAutoScrollCfg = null;
                    } catch (e) {}
                })();
            """.trimIndent()
        }
        val pxPerSec = (speedMultiplier.coerceIn(0.5f, 5.0f) * 72f).toInt()
        val dir = if (reverse) -1 else 1
        return """
            (function() {
                try {
                    window.__fevroAutoScrollCfg = { pxPerSec: $pxPerSec, dir: $dir };
                    if (window.__fevroAutoScrollRaf) return;
                    var lastTs = 0;
                    function step(ts) {
                        var cfg = window.__fevroAutoScrollCfg;
                        if (!cfg) { window.__fevroAutoScrollRaf = 0; return; }
                        if (lastTs > 0) {
                            var dt = Math.min(0.1, (ts - lastTs) / 1000);
                            window.scrollBy(0, cfg.dir * cfg.pxPerSec * dt);
                        }
                        lastTs = ts;
                        window.__fevroAutoScrollRaf = requestAnimationFrame(step);
                    }
                    window.__fevroAutoScrollRaf = requestAnimationFrame(step);
                } catch (e) {}
            })();
        """.trimIndent()
    }
}
