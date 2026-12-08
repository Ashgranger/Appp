package com.fevro.browser.viewmodel

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.BrowserPreferencesState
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
import com.fevro.browser.data.SitePermissionEntity
import com.fevro.browser.data.SiteTrackerExceptionEntity
import com.fevro.browser.data.SiteTrackerStatsEntity
import com.fevro.browser.data.TabLayoutMode
import com.fevro.browser.engine.NewsArticle
import com.fevro.browser.engine.NewsCategory
import com.fevro.browser.engine.SiteTrackerRecord
import com.fevro.browser.engine.TrackerLogEntry
import com.fevro.browser.engine.ReaderTtsUiState
import java.util.UUID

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
    val isIncognito: Boolean = false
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
    val isArchived: Boolean = false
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

enum class ActiveOverlay {
    NONE,
    OMNIBOX_SEARCH,
    TAB_SWITCHER,
    READER_VIEW,
    READING_LIST,
    VIEW_SOURCE,
    LIBRARY,
    DOWNLOADS,
    PASSWORDS,
    CUSTOMIZATION,
    SETTINGS,
    SITE_TRACKER_INSPECTOR,
    CRASH_REPORTS,
    NEWS_FEED_MANAGER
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
    val dismissedMediaPillTabId: String? = null,
    val findInPage: FindInPageState = FindInPageState(),
    val readerArticle: ReaderArticle? = null,
    val isExtractingReader: Boolean = false,
    val activeReaderFromOffline: Boolean = false,
    val readerTtsState: ReaderTtsUiState = ReaderTtsUiState(),
    val pageSourceCode: String = "",
    val isExtractingSource: Boolean = false,
    val contextMenuPayload: ContextMenuPayload? = null,
    val tabHistoryEntries: List<TabHistoryEntry> = emptyList(),
    // Tab Switcher Multi-Select, Search & Segments
    val tabSwitcherIncognitoSegment: Boolean = false,
    val tabSearchQuery: String = "",
    val activeTabGroupFilterId: String? = null,
    val isTabMultiSelectMode: Boolean = false,
    val selectedTabIds: Set<String> = emptySet(),
    val tabLayoutOverride: TabLayoutMode? = null,
    // Toolbar auto-hide visibility
    val isChromeVisible: Boolean = true,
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
    // System Default Browser status
    val isDefaultBrowser: Boolean = false,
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
            ?: searchEngines.firstOrNull()
            ?: SearchEngine("google", "Google", "https://www.google.com/search?q={query}")

    val normalTabs: List<TabSession>
        get() = tabs.filter { !it.isIncognito && !it.isArchived }.sortedBy { it.orderIndex }

    val archivedTabs: List<TabSession>
        get() = tabs.filter { !it.isIncognito && it.isArchived }.sortedByDescending { it.lastActiveAt }

    val incognitoTabs: List<TabSession>
        get() = tabs.filter { it.isIncognito }.sortedBy { it.orderIndex }

    val effectiveTabLayout: TabLayoutMode
        get() = tabLayoutOverride ?: preferences.tabLayoutMode
}
