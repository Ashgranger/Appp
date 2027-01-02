package com.fevro.browser.viewmodel

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.BrowserWorkspace
import com.fevro.browser.data.CrashReport
import com.fevro.browser.data.DownloadEntity
import com.fevro.browser.data.FeedbackEntry
import com.fevro.browser.data.FilterRuleEntity
import com.fevro.browser.data.FilterSubscriptionEntity
import com.fevro.browser.data.HistoryEntity
import com.fevro.browser.data.NewsFeedSourceEntity
import com.fevro.browser.data.ReadingListEntity
import com.fevro.browser.data.SavedCredential
import com.fevro.browser.data.SearchQueryHistoryEntity
import com.fevro.browser.data.ShieldAllowlistEntity
import com.fevro.browser.data.SiteNoteItem
import com.fevro.browser.data.SitePermissionEntity
import com.fevro.browser.data.SiteTrackerExceptionEntity
import com.fevro.browser.data.SiteTrackerStatsEntity
import com.fevro.browser.data.TabLayoutMode
import com.fevro.browser.data.UserScriptRule
import com.fevro.browser.data.WebArchiveItem
import com.fevro.browser.engine.DevNetworkEntry
import com.fevro.browser.engine.ExtractedPageMedia
import com.fevro.browser.engine.NewsArticle
import com.fevro.browser.engine.NewsCategory
import com.fevro.browser.engine.SiteTrackerRecord
import com.fevro.browser.engine.TrackerLogEntry
import com.fevro.browser.engine.ReaderTtsUiState
import java.util.UUID

object DefaultBrowserPromptPolicy {
    const val MIN_SESSIONS_BEFORE_PROMPT = 5
    const val MIN_PAGES_BEFORE_PROMPT = 20
    const val AUTO_DISMISS_MS = 6_000L
    const val DAY_MS = 24L * 60L * 60L * 1000L
    const val INITIAL_DELAY_MS = 2L * DAY_MS
    const val COOLDOWN_AFTER_FIRST_SHOW_MS = 3L * DAY_MS
    const val COOLDOWN_AFTER_SUBSEQUENT_SHOW_MS = 5L * DAY_MS

    fun shouldShow(
        isDefaultBrowser: Boolean,
        promptDismissed: Boolean,
        autoDismissedThisSession: Boolean = false,
        activeThisSession: Boolean = false,
        hasCompletedOnboarding: Boolean,
        isIncognito: Boolean,
        totalSessions: Int,
        totalPagesVisited: Int,
        firstSeenAtMs: Long,
        lastShownAtMs: Long = 0L,
        shownCount: Int = 0,
        nowMs: Long
    ): Boolean {
        if (isDefaultBrowser ||
            promptDismissed ||
            autoDismissedThisSession ||
            !hasCompletedOnboarding ||
            isIncognito
        ) {
            return false
        }
        if (totalSessions < MIN_SESSIONS_BEFORE_PROMPT ||
            totalPagesVisited < MIN_PAGES_BEFORE_PROMPT
        ) {
            return false
        }
        if (activeThisSession) {
            return true
        }
        if (firstSeenAtMs <= 0L || nowMs < firstSeenAtMs) {
            return false
        }
        if (shownCount <= 0) {
            return nowMs - firstSeenAtMs >= INITIAL_DELAY_MS
        }
        if (lastShownAtMs <= 0L || nowMs < lastShownAtMs) {
            return false
        }
        val requiredCooldownMs = if (shownCount == 1) {
            COOLDOWN_AFTER_FIRST_SHOW_MS
        } else {
            COOLDOWN_AFTER_SUBSEQUENT_SHOW_MS
        }
        return nowMs - lastShownAtMs >= requiredCooldownMs
    }
}

data class SiteCookieEntry(
    val name: String,
    val value: String
)

data class PdfViewerPayload(
    val uriString: String,
    val title: String
)

data class PendingExternalAppPrompt(
    val tabId: String,
    val rawUrl: String,
    val scheme: String,
    val displayLabel: String,
    val fallbackUrl: String? = null
)

data class SearchEngine(
    val id: String,
    val name: String,
    val searchUrlTemplate: String,
    val isCustom: Boolean = false
) {
    fun buildQueryUrl(query: String): String {
        val encoded = android.net.Uri.encode(query.trim())
        return if (searchUrlTemplate.contains("{query}")) {
            searchUrlTemplate.replace("{query}", encoded)
        } else {
            "$searchUrlTemplate$encoded"
        }
    }
}

object QuickSwitchSearchEngines {
    val ENGINE_IDS: List<String> = listOf("google", "duckduckgo", "bing")

    val FALLBACK_ENGINES: List<SearchEngine> = listOf(
        SearchEngine("google", "Google", "https://www.google.com/search?q={query}", false),
        SearchEngine("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q={query}", false),
        SearchEngine("bing", "Bing", "https://www.bing.com/search?q={query}", false)
    )

    fun resolve(allSearchEngines: List<SearchEngine>): List<SearchEngine> {
        return ENGINE_IDS.map { id ->
            allSearchEngines.firstOrNull { it.id == id }
                ?: FALLBACK_ENGINES.first { it.id == id }
        }
    }
}

enum class TabGroupColor(val label: String, val color: Color) {
    COBALT("Cobalt", Color(0xFF3B82F6)),
    EMERALD("Emerald", Color(0xFF10B981)),
    AMBER("Amber", Color(0xFFF59E0B)),
    CRIMSON("Crimson", Color(0xFFF43F5E)),
    VIOLET("Violet", Color(0xFF8B5CF6)),
    TEAL("Teal", Color(0xFF06B6D4))
}

data class TabGroup(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val color: TabGroupColor = TabGroupColor.COBALT,
    val isCollapsed: Boolean = false,
    val isIncognito: Boolean = false,
    val workspaceId: String = BrowserWorkspace.DEFAULT_ID
)

data class TabSession(
    val id: String = UUID.randomUUID().toString(),
    val orderIndex: Int = 0,
    val groupId: String? = null,
    val url: String = "",
    val title: String = "New Tab",
    val isIncognito: Boolean = false,
    val isDesktopMode: Boolean = false,
    val textZoomPercent: Int = 100,
    val isLoading: Boolean = false,
    val progress: Int = 0,
    val loadTimeMs: Long? = null,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
    val blockedCount: Int = 0,
    val blockedHosts: Map<String, Int> = emptyMap(),
    val trackerRecords: Map<String, SiteTrackerRecord> = emptyMap(),
    val recentTrackerLog: List<TrackerLogEntry> = emptyList(),
    val strippedParamsCount: Int = 0,
    val popupsBlockedCount: Int = 0,
    val hasError: Boolean = false,
    val errorDescription: String = "",
    val errorCode: Int = 0,
    val isOfflineError: Boolean = false,
    val isSecurityBlocked: Boolean = false,
    val securityBlockTitle: String = "",
    val canFallbackToHttp: Boolean = false,
    val isSafeBrowsingWarning: Boolean = false,
    val safeBrowsingThreatBadge: String = "",
    val safeBrowsingUrl: String = "",
    val isCryptoOrScamWarning: Boolean = false,
    val safeBrowsingFlaggedReason: String = "",
    val isReaderEligible: Boolean = false,
    val parentTabId: String? = null,
    val isPopupReturnDismissed: Boolean = false,
    val thumbnail: Bitmap? = null,
    val lastActiveAt: Long = System.currentTimeMillis(),
    val isArchived: Boolean = false,
    val isPinned: Boolean = false,
    val autoRefreshIntervalSec: Int = 0,
    val isMuted: Boolean = false,
    val mediaPlaybackRate: Float = 1.0f,
    val workspaceId: String = BrowserWorkspace.DEFAULT_ID,
    val isSleeping: Boolean = false
) {
    val isStartPage: Boolean
        get() = url.isBlank()

    val displayHost: String
        get() = if (url.isBlank()) {
            if (isIncognito) "Incognito" else "Start Page"
        } else {
            runCatching { android.net.Uri.parse(url).host?.removePrefix("www.") }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: url
        }

    val isSecure: Boolean
        get() = url.startsWith("https://", ignoreCase = true)
}

data class ClosedTabRecord(
    val url: String,
    val title: String,
    val isIncognito: Boolean,
    val groupId: String?,
    val isDesktopMode: Boolean
)

enum class SuggestionKind {
    OPEN_TAB,
    MOST_SEARCHED,
    BOOKMARK,
    HISTORY,
    WEB_SEARCH
}

data class OmniboxSuggestion(
    val title: String,
    val url: String,
    val kind: SuggestionKind = SuggestionKind.HISTORY,
    val engineName: String = "",
    val tabId: String? = null,
    val score: Int = 0
) {
    val isBookmark: Boolean
        get() = kind == SuggestionKind.BOOKMARK
}

data class MostVisitedSite(
    val host: String,
    val url: String,
    val title: String,
    val visitCount: Int,
    val lastVisitedAt: Long
)

data class ReaderBlock(
    val kind: String, // heading, paragraph, quote, list_item, code
    val text: String
)

data class ReaderArticle(
    val title: String,
    val byline: String,
    val siteName: String,
    val url: String,
    val wordCount: Int,
    val blocks: List<ReaderBlock>,
    val publishedDate: String = "",
    val leadImageUrl: String = "",
    val strippedClutterCount: Int = 0
) {
    val readingMinutes: Int
        get() = maxOf(1, (wordCount + 199) / 200)
}

data class FindInPageState(
    val isActive: Boolean = false,
    val query: String = "",
    val activeMatchIndex: Int = 0,
    val totalMatches: Int = 0
)

data class ElementZapperState(
    val isActive: Boolean = false,
    val tabId: String = "",
    val selectedSelector: String = "",
    val matchCount: Int = 0,
    val hiddenCount: Int = 0
)

data class SplitScreenState(
    val isActive: Boolean = false,
    val primaryTabId: String = "",
    val secondaryTabId: String = "",
    val splitRatio: Float = 0.5f
)

data class AutoScrollState(
    val isActive: Boolean = false,
    val tabId: String = "",
    val speedMultiplier: Float = 1.0f,
    val isPaused: Boolean = false,
    val reverse: Boolean = false
)

data class ContextMenuPayload(
    val url: String,
    val isImage: Boolean
)

data class TabHistoryEntry(
    val index: Int,
    val title: String,
    val url: String,
    val isCurrent: Boolean
)

data class PendingCredentialPrompt(
    val host: String,
    val originUrl: String,
    val username: String,
    val password: String,
    val isUpdate: Boolean
)

enum class SitePermissionKind(val label: String) {
    CAMERA("Camera"),
    MICROPHONE("Microphone"),
    LOCATION("Location")
}

data class PendingSitePermissionPrompt(
    val id: String,
    val host: String,
    val requestedKinds: List<SitePermissionKind>
)

data class PendingDownloadConfirmation(
    val url: String,
    val suggestedFileName: String,
    val userAgent: String?,
    val contentDisposition: String?,
    val mimeType: String?,
    val isIncognito: Boolean
)

data class PendingFileChooserRequest(
    val id: String,
    val acceptTypes: List<String>,
    val allowMultiple: Boolean,
    val isCaptureEnabled: Boolean = false,
    val title: String = ""
)

sealed class PendingWebDialog {
    abstract val id: String

    data class JsAlert(
        override val id: String,
        val host: String,
        val message: String
    ) : PendingWebDialog()

    data class JsConfirm(
        override val id: String,
        val host: String,
        val message: String
    ) : PendingWebDialog()

    data class JsPrompt(
        override val id: String,
        val host: String,
        val message: String,
        val defaultValue: String
    ) : PendingWebDialog()

    data class HttpAuth(
        override val id: String,
        val host: String,
        val realm: String
    ) : PendingWebDialog()
}

enum class DevConsoleLevel {
    LOG,
    INFO,
    WARN,
    ERROR,
    RESULT
}

data class DevConsoleEntry(
    val id: String = UUID.randomUUID().toString(),
    val level: DevConsoleLevel,
    val message: String,
    val source: String = "",
    val lineNumber: Int = 0,
    val timestampMs: Long = System.currentTimeMillis()
)

data class DevPageDiagnostics(
    val url: String = "",
    val title: String = "",
    val readyState: String = "",
    val charset: String = "",
    val viewportWidth: Int = 0,
    val viewportHeight: Int = 0,
    val devicePixelRatio: Float = 1f,
    val userAgent: String = "",
    val domNodeCount: Int = 0,
    val scriptCount: Int = 0,
    val stylesheetCount: Int = 0,
    val imageCount: Int = 0,
    val linkCount: Int = 0,
    val iframeCount: Int = 0,
    val dnsMs: Long = 0L,
    val tcpMs: Long = 0L,
    val ttfbMs: Long = 0L,
    val domInteractiveMs: Long = 0L,
    val loadCompleteMs: Long = 0L,
    val localStorageEntries: List<Pair<String, String>> = emptyList(),
    val sessionStorageEntries: List<Pair<String, String>> = emptyList(),
    val cookies: List<Pair<String, String>> = emptyList()
)

enum class ActiveOverlay {
    NONE,
    OMNIBOX_SEARCH,
    TAB_SWITCHER,
    READER_VIEW,
    READING_LIST,
    VIEW_SOURCE,
    DEV_TOOLS,
    USERSCRIPTS,
    PAGE_MEDIA,
    COMMAND_PALETTE,
    SITE_NOTES,
    LIBRARY,
    DOWNLOADS,
    PASSWORDS,
    CUSTOMIZATION,
    SETTINGS,
    AD_BLOCKER,
    SITE_TRACKER_INSPECTOR,
    CRASH_REPORTS,
    NEWS_FEED_MANAGER,
    QR_SCANNER,
    PDF_VIEWER
}

enum class ActiveBottomSheet {
    NONE,
    TOOLS_MENU,
    SHIELD_PANEL,
    SITE_PERMISSIONS,
    CONTEXT_MENU,
    TAB_HISTORY,
    SAVE_PASSWORD,
    FEEDBACK
}

enum class LibraryTab {
    BOOKMARKS,
    HISTORY
}

enum class CustomizationSection(val label: String) {
    THEME("Theme & Colors"),
    START_PAGE("Start Page"),
    NAVIGATION("Tabs & Gestures"),
    READER("Reader Style")
}

enum class SettingsSection(val label: String) {
    GENERAL("General"),
    ENGINE("Speed & Engine"),
    SHIELD("Shield & Privacy"),
    DOWNLOADS("Downloads"),
    ADVANCED("Advanced")
}

data class BrowserUiState(
    val tabs: List<TabSession> = emptyList(),
    val tabGroups: List<TabGroup> = emptyList(),
    val activeTabId: String = "",
    val hasLoadedPreferences: Boolean = false,
    val preferences: BrowserPreferencesState = BrowserPreferencesState(),
    val bookmarks: List<BookmarkEntity> = emptyList(),
    val speedDials: List<BookmarkEntity> = emptyList(),
    val mostVisitedSites: List<MostVisitedSite> = emptyList(),
    val history: List<HistoryEntity> = emptyList(),
    val downloads: List<DownloadEntity> = emptyList(),
    val downloadSpeedsById: Map<Long, Long> = emptyMap(),
    val filterSubscriptions: List<FilterSubscriptionEntity> = emptyList(),
    val userCustomFilterRules: List<FilterRuleEntity> = emptyList(),
    val allowlistedHosts: List<ShieldAllowlistEntity> = emptyList(),
    val sitePermissionsByHost: Map<String, SitePermissionEntity> = emptyMap(),
    val siteTrackerStats: List<SiteTrackerStatsEntity> = emptyList(),
    val siteTrackerExceptions: List<SiteTrackerExceptionEntity> = emptyList(),
    val pendingSitePermissionPrompt: PendingSitePermissionPrompt? = null,
    val readingList: List<ReadingListEntity> = emptyList(),
    val searchEngines: List<SearchEngine> = emptyList(),
    // Encrypted Local Password Manager & Feedback
    val savedCredentials: List<SavedCredential> = emptyList(),
    val neverSavePasswordHosts: Set<String> = emptySet(),
    val passwordVaultError: String? = null,
    val isPasswordVaultCorrupted: Boolean = false,
    val pendingCredentialPrompt: PendingCredentialPrompt? = null,
    val autofillMatchesForActiveTab: List<SavedCredential> = emptyList(),
    val autofillBannerDismissedForHost: String? = null,
    val feedbackEntries: List<FeedbackEntry> = emptyList(),
    val isSubmittingFeedback: Boolean = false,
    val feedbackErrorMessage: String? = null,
    // Crash Reports & Post-Crash Recovery
    val crashReports: List<CrashReport> = emptyList(),
    val pendingCrashRecoveryReport: CrashReport? = null,
    val sendingCrashReportIds: Set<String> = emptySet(),
    val activeOverlay: ActiveOverlay = ActiveOverlay.NONE,
    val activeSheet: ActiveBottomSheet = ActiveBottomSheet.NONE,
    val activeLibraryTab: LibraryTab = LibraryTab.BOOKMARKS,
    val activeCustomizationSection: CustomizationSection = CustomizationSection.THEME,
    val activeSettingsSection: SettingsSection = SettingsSection.GENERAL,
    val pendingDownloadConfirmation: PendingDownloadConfirmation? = null,
    val pendingFileChooser: PendingFileChooserRequest? = null,
    val pendingWebDialog: PendingWebDialog? = null,
    val consumedClipboardUrls: Set<String> = emptySet(),
    val activeMediaTabId: String? = null,
    val activeMediaTitle: String = "",
    val isWebMediaPlaying: Boolean = false,
    val isWebVideoPlaying: Boolean = false,
    val activeVideoWidth: Int = 0,
    val activeVideoHeight: Int = 0,
    val omniboxQuery: String = "",
    val omniboxSuggestions: List<OmniboxSuggestion> = emptyList(),
    val omniboxInlineCompletion: String? = null,
    val mostSearchedQueries: List<SearchQueryHistoryEntity> = emptyList(),
    val isLoadingRemoteSuggestions: Boolean = false,
    val omniboxInstantAnswer: String? = null,
    val matchingOpenTabs: List<TabSession> = emptyList(),
    val pendingShareText: String? = null,
    val pendingVoiceSearchNonce: Long = 0L,
    val dismissedMediaPillTabId: String? = null,
    val findInPage: FindInPageState = FindInPageState(),
    val readerArticle: ReaderArticle? = null,
    val isExtractingReader: Boolean = false,
    val activeReaderFromOffline: Boolean = false,
    val readerTtsState: ReaderTtsUiState = ReaderTtsUiState(),
    val pageSourceCode: String = "",
    val isExtractingSource: Boolean = false,
    val devConsoleEntriesByTab: Map<String, List<DevConsoleEntry>> = emptyMap(),
    val devNetworkEntriesByTab: Map<String, List<DevNetworkEntry>> = emptyMap(),
    val devPageDiagnostics: DevPageDiagnostics? = null,
    val isLoadingDevDiagnostics: Boolean = false,
    val userScriptRules: List<UserScriptRule> = emptyList(),
    val qrSharePayload: Pair<String, String>? = null,
    val elementZapper: ElementZapperState = ElementZapperState(),
    val webArchives: List<WebArchiveItem> = emptyList(),
    val extractedPageMedia: List<ExtractedPageMedia> = emptyList(),
    val isExtractingPageMedia: Boolean = false,
    val siteNotes: List<SiteNoteItem> = emptyList(),
    val activeSiteNotesHost: String = SiteNoteItem.GLOBAL_HOST,
    val splitScreen: SplitScreenState = SplitScreenState(),
    val workspaces: List<BrowserWorkspace> = listOf(BrowserWorkspace.DEFAULT),
    val activeWorkspaceId: String = BrowserWorkspace.DEFAULT_ID,
    val isIncognitoLocked: Boolean = false,
    val autoScroll: AutoScrollState = AutoScrollState(),
    val activeWebViewPoolCount: Int = 0,
    val contextMenuPayload: ContextMenuPayload? = null,
    val tabHistoryEntries: List<TabHistoryEntry> = emptyList(),
    // Tab Switcher Multi-Select, Search & Segments
    val tabSwitcherIncognitoSegment: Boolean = false,
    val tabSearchQuery: String = "",
    val activeTabGroupFilterId: String? = null,
    val isTabMultiSelectMode: Boolean = false,
    val selectedTabIds: Set<String> = emptySet(),
    val tabLayoutOverride: TabLayoutMode? = null,
    // Toolbar auto-hide visibility & scroll-reactive top status strip
    val isChromeVisible: Boolean = true,
    val isViewportAtTop: Boolean = true,
    // Filter list update status
    val isUpdatingFilterLists: Boolean = false,
    val activeRuleCount: Int = 0,
    // Live Start Page News Feed & Manager
    val selectedNewsCategory: NewsCategory = NewsCategory.TOP_STORIES,
    val newsArticles: List<NewsArticle> = emptyList(),
    val newsFeedSources: List<NewsFeedSourceEntity> = emptyList(),
    val isLoadingNews: Boolean = false,
    val newsError: String? = null,
    val isProbingNewsFeed: Boolean = false,
    val newsFeedProbeError: String? = null,
    // Smooth tab transition direction (-1 = back/left, +1 = forward/right, 0 = zoom/fade)
    val tabTransitionDirection: Int = 0,
    // System Default Browser status & delayed prompt eligibility
    val isDefaultBrowser: Boolean = false,
    val defaultBrowserBannerAutoDismissed: Boolean = false,
    val defaultBrowserBannerActiveThisSession: Boolean = false,
    val defaultBrowserPromptCheckTimeMs: Long = System.currentTimeMillis(),
    val totalSessions: Int = 0,
    val totalPagesVisited: Int = 0,
    val pendingExternalAppPrompt: PendingExternalAppPrompt? = null,
    val activePdfViewer: PdfViewerPayload? = null,
    // Live Network Connectivity State
    val isOnline: Boolean = true,
    val networkTransportLabel: String = "Online",
    val showReconnectedBanner: Boolean = false,
    val offlineBannerDismissed: Boolean = false,
    val isPlayingOfflineGame: Boolean = false,
    // Snackbar / Undo messages
    val snackbarMessage: String? = null,
    val canUndoClosedTabs: Boolean = false,
    val canUndoDismissedMostVisited: Boolean = false
) {
    val shouldShowDelayedDefaultBrowserPrompt: Boolean
        get() = DefaultBrowserPromptPolicy.shouldShow(
            isDefaultBrowser = isDefaultBrowser,
            promptDismissed = preferences.defaultBrowserPromptDismissed,
            autoDismissedThisSession = defaultBrowserBannerAutoDismissed,
            activeThisSession = defaultBrowserBannerActiveThisSession,
            hasCompletedOnboarding = preferences.hasCompletedOnboarding,
            isIncognito = activeTab?.isIncognito == true,
            totalSessions = totalSessions,
            totalPagesVisited = totalPagesVisited,
            firstSeenAtMs = preferences.defaultBrowserPromptFirstSeenAtMs,
            lastShownAtMs = preferences.defaultBrowserPromptLastShownAtMs,
            shownCount = preferences.defaultBrowserPromptShownCount,
            nowMs = defaultBrowserPromptCheckTimeMs
        )

    val unreadReadingListCount: Int
        get() = readingList.count { !it.isRead }
    val enabledNewsCategories: List<NewsCategory>
        get() {
            val disabled = preferences.newsDisabledCategories
            val hasCustomSources = newsFeedSources.any {
                it.isEnabled && it.categoryName == NewsCategory.CUSTOM.name
            }
            val list = NewsCategory.entries.filter { cat ->
                if (cat == NewsCategory.CUSTOM) {
                    hasCustomSources && cat.name !in disabled
                } else {
                    cat.name !in disabled
                }
            }
            return list.ifEmpty { listOf(NewsCategory.TOP_STORIES) }
        }
    val activeTab: TabSession?
        get() = tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()

    val activeParentTab: TabSession?
        get() = activeTab?.parentTabId?.let { pid ->
            if (pid == activeTab?.id) null else tabs.firstOrNull { it.id == pid }
        }

    val activeTabGroup: TabGroup?
        get() = activeTab?.groupId?.let { gid -> tabGroups.firstOrNull { it.id == gid } }

    val activeSearchEngine: SearchEngine
        get() = searchEngines.firstOrNull { it.id == preferences.defaultSearchEngineId }
            ?: QuickSwitchSearchEngines.FALLBACK_ENGINES.firstOrNull { it.id == preferences.defaultSearchEngineId }
            ?: searchEngines.firstOrNull()
            ?: if (com.fevro.browser.data.RegionDetector.isChinaMainland) {
                SearchEngine("baidu", "百度 (Baidu)", "https://m.baidu.com/s?word={query}")
            } else {
                SearchEngine("google", "Google", "https://www.google.com/search?q={query}")
            }

    val normalTabs: List<TabSession>
        get() = tabs
            .filter { !it.isIncognito && !it.isArchived && it.workspaceId == activeWorkspaceId }
            .sortedWith(compareByDescending<TabSession> { it.isPinned }.thenBy { it.orderIndex })

    val allNormalActiveTabs: List<TabSession>
        get() = tabs.filter { !it.isIncognito && !it.isArchived }

    val sleepingTabCount: Int
        get() = tabs.count { it.isSleeping && !it.isArchived }

    val activeWorkspace: BrowserWorkspace
        get() = workspaces.firstOrNull { it.id == activeWorkspaceId } ?: BrowserWorkspace.DEFAULT

    val archivedTabs: List<TabSession>
        get() = tabs.filter { !it.isIncognito && it.isArchived }.sortedByDescending { it.lastActiveAt }

    val incognitoTabs: List<TabSession>
        get() = tabs
            .filter { it.isIncognito }
            .sortedWith(compareByDescending<TabSession> { it.isPinned }.thenBy { it.orderIndex })

    val activeTabConsoleEntries: List<DevConsoleEntry>
        get() = devConsoleEntriesByTab[activeTabId].orEmpty()

    val activeTabNetworkEntries: List<DevNetworkEntry>
        get() = devNetworkEntriesByTab[activeTabId].orEmpty()

    val activeSiteHasNote: Boolean
        get() {
            val host = activeTab?.takeIf { !it.isStartPage }?.displayHost ?: return false
            val key = SiteNoteItem.normalizeHostKey(host)
            return siteNotes.any { it.host == key && !it.isEmpty }
        }

    val effectiveTabLayout: TabLayoutMode
        get() = tabLayoutOverride ?: preferences.tabLayoutMode
}
