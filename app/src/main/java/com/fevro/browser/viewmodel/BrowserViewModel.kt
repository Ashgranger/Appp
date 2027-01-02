package com.fevro.browser.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fevro.browser.BuildConfig
import com.fevro.browser.MainActivity
import com.fevro.browser.data.AppAnalyticsTracker
import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.BrowserPreferencesStore
import com.fevro.browser.data.BrowserRepository
import com.fevro.browser.data.CrashReport
import com.fevro.browser.data.CrashReportKind
import com.fevro.browser.data.CrashReportManager
import com.fevro.browser.data.EncryptedPasswordStore
import com.fevro.browser.data.FeedbackStore
import com.fevro.browser.data.FirebaseCrashReportRepository
import com.fevro.browser.data.FirebaseFeedbackRepository
import com.fevro.browser.data.MixedContentPolicy
import com.fevro.browser.data.PersistedTabEntity
import com.fevro.browser.data.PersistedTabGroupEntity
import com.fevro.browser.data.PrivacyLevel
import com.fevro.browser.data.ReadingListEntity
import com.fevro.browser.data.SavedCredential
import com.fevro.browser.data.SearchQueryHistoryEntity
import com.fevro.browser.data.SecureDnsProvider
import com.fevro.browser.data.SitePermissionEntity
import com.fevro.browser.data.SitePermissionPolicy
import com.fevro.browser.data.StartupBehavior
import com.fevro.browser.data.SwiftWebDatabase
import com.fevro.browser.data.TabAutoArchivePeriod
import com.fevro.browser.data.TabLayoutMode
import com.fevro.browser.data.TabOpenPosition
import com.fevro.browser.data.TabSleepTimeout
import com.fevro.browser.engine.BrowserEngineGuards
import com.fevro.browser.engine.BrowserMediaCommand
import com.fevro.browser.engine.BrowserMediaHub
import com.fevro.browser.engine.BrowserMediaSource
import com.fevro.browser.engine.NetworkConnectivityMonitor
import com.fevro.browser.engine.NewsCategory
import com.fevro.browser.engine.NewsFeedService
import com.fevro.browser.engine.OmniboxBangsEngine
import com.fevro.browser.engine.OmniboxMathEvaluator
import com.fevro.browser.engine.OmniboxSuggestionRanker
import com.fevro.browser.engine.ReaderTtsController
import com.fevro.browser.engine.SafeBrowsingGuard
import com.fevro.browser.engine.SafeBrowsingThreatInfo
import com.fevro.browser.engine.SearchSuggestionService
import com.fevro.browser.engine.SecureDnsResolver
import com.fevro.browser.engine.SiteTrackerRecord
import com.fevro.browser.engine.SwiftDownloadEngine
import com.fevro.browser.engine.SwiftShieldEngine
import com.fevro.browser.engine.TrackerBlockDecision
import com.fevro.browser.engine.TrackerCategory
import com.fevro.browser.engine.TrackerDirectory
import com.fevro.browser.engine.TrackerLogEntry
import com.fevro.browser.engine.WebTextSelectionAction
import com.fevro.browser.engine.WebViewSessionListener
import com.fevro.browser.engine.WebViewSessionManager
import com.fevro.browser.ui.screens.isApkDownload
import com.fevro.browser.util.SettingsBackupHelper
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import com.fevro.browser.localization.AppLanguage
import com.fevro.browser.util.DefaultBrowserHelper
import com.fevro.browser.util.ImportExportHelper
import org.json.JSONArray
import org.json.JSONObject

class BrowserViewModel(application: Application) : AndroidViewModel(application), WebViewSessionListener {

    private val database = SwiftWebDatabase.getInstance(application)
    private val prefsStore = BrowserPreferencesStore(application)
    private val repository = BrowserRepository(application, database, prefsStore)
    val passwordStore = EncryptedPasswordStore(application)
    private val userScriptStore = com.fevro.browser.data.UserScriptStore(application)
    private val webArchiveStore = com.fevro.browser.data.WebArchiveStore(application)
    private val siteNoteStore = com.fevro.browser.data.SiteNoteStore(application)
    private val workspaceStore = com.fevro.browser.data.WorkspaceStore(application)
    val feedbackStore = FeedbackStore(application)
    private val firebaseFeedbackRepository = FirebaseFeedbackRepository(application)
    private val firebaseCrashReportRepository = FirebaseCrashReportRepository(application)
    val analyticsTracker = AppAnalyticsTracker(application)
    val shieldEngine = SwiftShieldEngine()
    val downloadEngine = SwiftDownloadEngine(application, database.downloadDao())
    val sessionManager = WebViewSessionManager(application, shieldEngine, this)
    val readerTtsController = ReaderTtsController(application)
    private val networkMonitor = NetworkConnectivityMonitor(application)
    private val searchSuggestionService = SearchSuggestionService()
    private val newsFeedService = NewsFeedService()

    private val _uiState = MutableStateFlow(BrowserUiState())
    val uiState: StateFlow<BrowserUiState> = _uiState.asStateFlow()

    // Fullscreen video state (kept out of data class to avoid equals/hashCode overhead on View)
    private val _fullscreenCustomView = MutableStateFlow<Pair<View, WebChromeClient.CustomViewCallback>?>(null)
    val fullscreenCustomView: StateFlow<Pair<View, WebChromeClient.CustomViewCallback>?> = _fullscreenCustomView.asStateFlow()

    private val clipboardPrefs = application.getSharedPreferences("fevro_clipboard_prefs", Context.MODE_PRIVATE)
    private val closedTabUndoBuffer = mutableListOf<ClosedTabRecord>()
    private var lastDismissedMostVisitedHost: String? = null
    private var autocompleteJob: Job? = null
    private var remoteSuggestJob: Job? = null
    private var newsFeedJob: Job? = null
    private var sessionPersistJob: Job? = null
    @Volatile
    private var isSessionRestored = false
    private var pendingBlockedIncrements = 0L
    private var blockedFlushJob: Job? = null
    private val pendingTabBlockedIncrements = mutableMapOf<String, Int>()
    private val pendingTabBlockedHosts = mutableMapOf<String, MutableMap<String, Int>>()
    private val pendingTabTrackerEvents = mutableMapOf<String, MutableList<Pair<String, TrackerBlockDecision>>>()
    private val pendingSiteStatsDeltas = mutableMapOf<String, MutableList<TrackerBlockDecision>>()
    private val trackerLogSequence = java.util.concurrent.atomic.AtomicLong(1L)
    private var tabBlockedUiFlushJob: Job? = null
    private var siteTrackerDbFlushJob: Job? = null
    private var reconnectedBannerJob: Job? = null
    private var autoReloadJob: Job? = null
    private val autoRefreshJobsByTab = mutableMapOf<String, Job>()
    private val pendingNetworkLogsByTab = mutableMapOf<String, MutableList<com.fevro.browser.engine.DevNetworkEntry>>()
    private var networkLogFlushJob: Job? = null
    private val lastAnalyticsUrlByTab = HashMap<String, String>()
    private val exitCleanupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        val initialTab = TabSession(orderIndex = 0)
        val persistedConsumed = clipboardPrefs.getStringSet("consumed_urls", emptySet())
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()
        _uiState.update {
            it.copy(
                tabs = listOf(initialTab),
                activeTabId = initialTab.id,
                searchEngines = BrowserRepository.BUILT_IN_SEARCH_ENGINES,
                activeRuleCount = shieldEngine.activeRuleCount(),
                consumedClipboardUrls = persistedConsumed
            )
        }

        com.fevro.browser.data.CrashReportManager.onCrashRecorded = { kind, didCrash ->
            analyticsTracker.recordCrashEvent(kind.name.lowercase(java.util.Locale.ROOT), didCrash)
        }

        BrowserMediaHub.setCommandHandler { source, tabId, command ->
            viewModelScope.launch(Dispatchers.Main) {
                when (source) {
                    BrowserMediaSource.TTS -> {
                        when (command) {
                            BrowserMediaCommand.PLAY -> readerTtsController.play(_uiState.value.readerArticle)
                            BrowserMediaCommand.PAUSE -> readerTtsController.pause()
                            BrowserMediaCommand.TOGGLE_PLAY_PAUSE -> ttsTogglePlayPause()
                            BrowserMediaCommand.NEXT,
                            BrowserMediaCommand.SEEK_FORWARD -> ttsSkipNext()
                            BrowserMediaCommand.PREVIOUS,
                            BrowserMediaCommand.SEEK_BACKWARD -> ttsSkipPrevious()
                            BrowserMediaCommand.STOP -> ttsStop()
                        }
                    }
                    BrowserMediaSource.WEB_MEDIA -> {
                        sessionManager.controlWebMedia(tabId, command)
                        if (command == BrowserMediaCommand.STOP) {
                            clearMediaStateForTab(tabId)
                        }
                    }
                }
            }
        }

        // Standby WebView pre-warming is deferred until preferences load and onboarding is completed
        // (and skipped automatically on virtualized/emulated GPUs).

        viewModelScope.launch {
            runCatching {
                restorePersistedSession()
                observeTabSessionPersistence()
            }.onFailure { if (it is CancellationException) throw it }
        }

        com.fevro.browser.data.RegionDetector.init(application)

        viewModelScope.launch {
            runCatching {
                repository.ensureSeeded()
                repository.preferencesStore.migrateLegacyStandardDefaultsIfNeeded()
                repository.preferencesStore.migrateNewsMagazineDefaultIfNeeded()
                val prefs = repository.preferencesFlow.first()
                val canAutoUpdateFilters = (!requiresPrivacyConsentPopup() || prefs.hasAcceptedPrivacyPolicy) &&
                    !com.fevro.browser.data.RegionDetector.isChinaMainland &&
                    repository.shouldAutoUpdateFilters(prefs)
                if (canAutoUpdateFilters) {
                    launch { updateFilterListsNow(silent = true) }
                }
            }.onFailure { if (it is CancellationException) throw it }
        }

        analyticsTracker.setAnalyticsCollectionEnabled(
            isAnalyticsAllowedNow(
                prefsAccepted = com.fevro.browser.ui.components.PrivacyConsentStore.isAccepted(application)
            )
        )
        CrashReportManager.install(application)
        refreshDefaultBrowserStatus()

        observeLocalStores()
        observeNetworkConnectivity()
        viewModelScope.launch {
            analyticsTracker.metricsFlow.collect { metrics ->
                _uiState.update { state ->
                    if (state.totalSessions == metrics.totalSessions &&
                        state.totalPagesVisited == metrics.totalPagesVisited
                    ) {
                        state
                    } else {
                        state.copy(
                            totalSessions = metrics.totalSessions,
                            totalPagesVisited = metrics.totalPagesVisited
                        )
                    }
                }
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            val rules = userScriptStore.loadRules()
            val archives = webArchiveStore.loadArchives()
            val notes = siteNoteStore.loadNotes()
            val workspaces = workspaceStore.loadWorkspaces()
            sessionManager.updateUserScriptRules(rules)
            _uiState.update {
                it.copy(
                    userScriptRules = rules,
                    webArchives = archives,
                    siteNotes = notes,
                    workspaces = workspaces
                )
            }
        }
        viewModelScope.launch {
            runCatching {
                val prefs = repository.preferencesFlow.first()
                if (prefs.startPageShowNews) {
                    refreshNewsFeed(forceRefresh = false)
                }
            }.onFailure { if (it is CancellationException) throw it }
        }
    }

    private fun observeNetworkConnectivity() {
        val initial = networkMonitor.refreshNow()
        _uiState.update {
            it.copy(
                isOnline = initial.isOnline,
                networkTransportLabel = initial.transportLabel
            )
        }
        viewModelScope.launch {
            var previousOnline = initial.isOnline
            networkMonitor.state.collect { status ->
                val wentOffline = previousOnline && !status.isOnline
                val cameBackOnline = !previousOnline && status.isOnline
                previousOnline = status.isOnline

                if (wentOffline) {
                    reconnectedBannerJob?.cancel()
                    autoReloadJob?.cancel()
                    _uiState.update {
                        it.copy(
                            isOnline = false,
                            networkTransportLabel = status.transportLabel,
                            showReconnectedBanner = false,
                            offlineBannerDismissed = false
                        )
                    }
                } else if (cameBackOnline) {
                    _uiState.update {
                        it.copy(
                            isOnline = true,
                            networkTransportLabel = status.transportLabel,
                            showReconnectedBanner = true,
                            offlineBannerDismissed = false
                        )
                    }
                    reconnectedBannerJob?.cancel()
                    reconnectedBannerJob = viewModelScope.launch {
                        delay(2400)
                        _uiState.update { it.copy(showReconnectedBanner = false) }
                    }

                    // Auto-reload queued offline tab once network routing settles (unless user is mid-game)
                    autoReloadJob?.cancel()
                    autoReloadJob = viewModelScope.launch {
                        delay(400)
                        val current = _uiState.value
                        val active = current.activeTab
                        if (current.isOnline &&
                            active != null &&
                            active.hasError &&
                            active.isOfflineError &&
                            !current.isPlayingOfflineGame
                        ) {
                            reloadActiveTab()
                        }
                        if (current.isOnline &&
                            current.preferences.startPageShowNews &&
                            current.newsError != null &&
                            current.newsArticles.isEmpty()
                        ) {
                            refreshNewsFeed(forceRefresh = true)
                        }
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isOnline = status.isOnline,
                            networkTransportLabel = status.transportLabel
                        )
                    }
                }
            }
        }
    }

    fun dismissOfflineBanner() {
        _uiState.update { it.copy(offlineBannerDismissed = true) }
    }

    fun setPlayingOfflineGame(playing: Boolean) {
        _uiState.update { it.copy(isPlayingOfflineGame = playing) }
    }

    fun retryOfflineActiveTab() {
        val status = networkMonitor.refreshNow()
        _uiState.update {
            it.copy(
                isOnline = status.isOnline,
                networkTransportLabel = status.transportLabel
            )
        }
        if (!status.isOnline && !networkMonitor.hasAnyNetworkInterface()) {
            showMessage("Still offline — turn on Wi-Fi or mobile data")
            return
        }
        reloadActiveTab()
    }

    private suspend fun restorePersistedSession() {
        val prefs = repository.preferencesFlow.first()
        when (prefs.startupBehavior) {
            StartupBehavior.START_PAGE -> {
                isSessionRestored = true
                return
            }
            StartupBehavior.CUSTOM_HOME -> {
                val customHome = prefs.customHomepageUrl.trim()
                if (customHome.isNotBlank()) {
                    val resolved = resolveInputToUrl(customHome)
                    val initialTab = _uiState.value.activeTab
                    if (initialTab != null && initialTab.isStartPage) {
                        navigateActiveTab(resolved)
                    }
                }
                isSessionRestored = true
                return
            }
            StartupBehavior.CONTINUE_LAST -> Unit
        }

        val (savedGroups, savedTabs) = runCatching {
            repository.loadPersistedSession()
        }.getOrDefault(emptyList<PersistedTabGroupEntity>() to emptyList<PersistedTabEntity>())

        if (savedTabs.isNotEmpty()) {
            val current = _uiState.value
            val untouchedDefaultTab = current.tabs.size == 1 &&
                current.tabs.first().isStartPage &&
                !current.tabs.first().isIncognito
            if (untouchedDefaultTab) {
                val validWorkspaceIds = current.workspaces.map { it.id }.toSet()
                val restoredGroups = savedGroups.map { g ->
                    TabGroup(
                        id = g.id,
                        name = g.name,
                        color = TabGroupColor.entries.firstOrNull { it.name == g.colorName } ?: TabGroupColor.COBALT,
                        isCollapsed = g.isCollapsed,
                        isIncognito = false,
                        workspaceId = g.workspaceId.takeIf { it in validWorkspaceIds }
                            ?: com.fevro.browser.data.BrowserWorkspace.DEFAULT_ID
                    )
                }
                val validGroupIds = restoredGroups.map { it.id }.toSet()
                val nonArchivedSaved = savedTabs.filterNot { it.isArchived }
                val activeId = savedTabs.firstOrNull { it.isActive && !it.isArchived }?.id
                    ?: nonArchivedSaved.firstOrNull()?.id
                    ?: savedTabs.first().id
                val restoredTabs = savedTabs.mapIndexed { idx, t ->
                    val wsId = t.workspaceId.takeIf { it in validWorkspaceIds }
                        ?: com.fevro.browser.data.BrowserWorkspace.DEFAULT_ID
                    TabSession(
                        id = t.id,
                        orderIndex = idx,
                        groupId = t.groupId?.takeIf { it in validGroupIds },
                        url = t.url,
                        title = t.title.ifBlank { if (t.url.isBlank()) "New Tab" else t.url },
                        isIncognito = false,
                        isDesktopMode = t.isDesktopMode,
                        textZoomPercent = t.textZoomPercent.coerceIn(50, 200),
                        parentTabId = t.parentTabId,
                        lastActiveAt = t.lastActiveAt.takeIf { it > 0L } ?: System.currentTimeMillis(),
                        isArchived = t.isArchived,
                        workspaceId = wsId,
                        isPinned = t.isPinned,
                        isSleeping = t.isSleeping && t.id != activeId && !t.isPinned && t.url.isNotBlank() && !t.isArchived
                    )
                }
                val activeRestored = restoredTabs.firstOrNull { it.id == activeId }?.copy(isArchived = false, isSleeping = false)
                    ?: restoredTabs.first().copy(isArchived = false, isSleeping = false)
                val normalizedRestored = restoredTabs.map {
                    if (it.id == activeRestored.id) activeRestored else it
                }

                _uiState.update { state ->
                    state.copy(
                        tabs = normalizedRestored,
                        tabGroups = restoredGroups,
                        activeTabId = activeRestored.id,
                        activeWorkspaceId = activeRestored.workspaceId
                    )
                }
                if (!activeRestored.isStartPage) {
                    updateTab(activeRestored.id) { it.copy(isLoading = true, progress = 10) }
                    runCatching {
                        sessionManager.loadUrl(
                            tabId = activeRestored.id,
                            url = activeRestored.url,
                            isIncognito = false,
                            isDesktopMode = activeRestored.isDesktopMode,
                            textZoomPercent = activeRestored.textZoomPercent
                        )
                    }.onFailure {
                        updateTab(activeRestored.id) {
                            it.copy(
                                isLoading = false,
                                hasError = true,
                                errorDescription = "Unable to initialize the web engine for this tab. Tap Retry or Start Page."
                            )
                        }
                    }
                }
            }
        }
        isSessionRestored = true
        autoArchiveStaleTabs()
    }

    private fun observeTabSessionPersistence() {
        viewModelScope.launch {
            _uiState
                .map { state -> buildSessionSnapshot(state) }
                .distinctUntilChanged()
                .drop(1)
                .collect { (groups, tabs) ->
                    if (!isSessionRestored) return@collect
                    sessionPersistJob?.cancel()
                    sessionPersistJob = viewModelScope.launch {
                        delay(350L)
                        repository.savePersistedSession(groups, tabs)
                    }
                }
        }
    }

    fun persistOpenTabsNow() {
        if (!isSessionRestored) return
        val (groups, tabs) = buildSessionSnapshot(_uiState.value)
        sessionPersistJob?.cancel()
        viewModelScope.launch {
            repository.savePersistedSession(groups, tabs)
        }
    }

    private fun buildSessionSnapshot(
        state: BrowserUiState
    ): Pair<List<PersistedTabGroupEntity>, List<PersistedTabEntity>> {
        // Strictly never persist Incognito tabs or Incognito tab groups to disk
        val normalGroups = state.tabGroups
            .filterNot { it.isIncognito }
            .mapIndexed { idx, g ->
                PersistedTabGroupEntity(
                    id = g.id,
                    name = g.name,
                    colorName = g.color.name,
                    isCollapsed = g.isCollapsed,
                    orderIndex = idx,
                    workspaceId = g.workspaceId
                )
            }
        val validGroupIds = normalGroups.map { it.id }.toSet()
        val normalTabs = state.tabs
            .filterNot { it.isIncognito }
            .sortedBy { it.orderIndex }
            .mapIndexed { idx, t ->
                PersistedTabEntity(
                    id = t.id,
                    orderIndex = idx,
                    groupId = t.groupId?.takeIf { it in validGroupIds },
                    url = t.url,
                    title = t.title,
                    isDesktopMode = t.isDesktopMode,
                    textZoomPercent = t.textZoomPercent,
                    parentTabId = t.parentTabId,
                    isActive = t.id == state.activeTabId,
                    lastActiveAt = t.lastActiveAt,
                    isArchived = t.isArchived,
                    workspaceId = t.workspaceId,
                    isPinned = t.isPinned,
                    isSleeping = t.isSleeping
                )
            }
        return normalGroups to normalTabs
    }

    fun selectNewsCategory(category: NewsCategory) {
        if (!_uiState.value.preferences.startPageShowNews) return
        if (_uiState.value.selectedNewsCategory == category && _uiState.value.newsArticles.isNotEmpty()) {
            return
        }
        _uiState.update {
            it.copy(
                selectedNewsCategory = category,
                newsError = null
            )
        }
        refreshNewsFeed(forceRefresh = false)
    }

    fun refreshNewsFeed(forceRefresh: Boolean = true) {
        if (!_uiState.value.preferences.startPageShowNews) return
        val category = _uiState.value.selectedNewsCategory
        val prefs = _uiState.value.preferences
        newsFeedJob?.cancel()
        newsFeedJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingNews = true, newsError = null) }
            val sources = _uiState.value.newsFeedSources.ifEmpty {
                repository.getNewsFeedSourcesOnce()
            }
            val countryHint = runCatching {
                val tm = getApplication<Application>()
                    .getSystemService(Context.TELEPHONY_SERVICE) as? android.telephony.TelephonyManager
                tm?.networkCountryIso?.takeIf { it.isNotBlank() }
                    ?: tm?.simCountryIso?.takeIf { it.isNotBlank() }
            }.getOrNull()
            val result = newsFeedService.fetchArticlesForSources(
                category = category,
                enabledSources = sources,
                mutedSources = prefs.newsMutedSources,
                mutedKeywords = prefs.newsMutedKeywords,
                forceRefresh = forceRefresh,
                localCountryHint = countryHint
            )
            result.fold(
                onSuccess = { batch ->
                    val fetchedAt = System.currentTimeMillis()
                    if (batch.sourceArticleCounts.isNotEmpty()) {
                        launch(Dispatchers.IO) {
                            batch.sourceArticleCounts.forEach { (sourceId, count) ->
                                repository.updateNewsFeedSourceStats(sourceId, fetchedAt, count)
                            }
                        }
                    }
                    _uiState.update {
                        if (it.selectedNewsCategory != category) it
                        else it.copy(
                            newsArticles = batch.articles,
                            isLoadingNews = false,
                            newsError = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        if (it.selectedNewsCategory != category) it
                        else it.copy(
                            isLoadingNews = false,
                            newsError = error.message ?: "Unable to load news headlines right now."
                        )
                    }
                }
            )
        }
    }

    // --- News Feed Manager ---

    fun openNewsFeedManager() {
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.NEWS_FEED_MANAGER,
                activeSheet = ActiveBottomSheet.NONE,
                newsFeedProbeError = null
            )
        }
    }

    fun clearNewsFeedProbeError() {
        _uiState.update { it.copy(newsFeedProbeError = null) }
    }

    fun toggleNewsFeedSource(id: String, enabled: Boolean) {
        viewModelScope.launch {
            repository.toggleNewsFeedSource(id, enabled)
            newsFeedService.clearCache()
            if (_uiState.value.preferences.startPageShowNews) {
                refreshNewsFeed(forceRefresh = true)
            }
        }
    }

    fun addCustomNewsFeed(
        url: String,
        customTitle: String,
        category: NewsCategory,
        onAdded: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingNewsFeed = true, newsFeedProbeError = null) }
            val probe = newsFeedService.probeFeed(url)
            probe.fold(
                onSuccess = { info ->
                    val finalTitle = customTitle.trim().ifBlank { info.detectedTitle }
                    val saved = repository.addCustomNewsFeedSource(
                        name = finalTitle,
                        feedUrl = info.normalizedUrl,
                        categoryName = category.name,
                        articleCount = info.articleCount
                    )
                    if (saved != null) {
                        updatePreferences { prefs ->
                            prefs.copy(
                                startPageShowNews = true,
                                newsDisabledCategories = prefs.newsDisabledCategories - category.name
                            )
                        }
                        _uiState.update {
                            it.copy(
                                isProbingNewsFeed = false,
                                newsFeedProbeError = null,
                                selectedNewsCategory = category
                            )
                        }
                        newsFeedService.clearCache()
                        refreshNewsFeed(forceRefresh = true)
                        showMessage("Added \"${saved.name}\" (${info.articleCount} stories found)")
                        onAdded()
                    } else {
                        _uiState.update {
                            it.copy(
                                isProbingNewsFeed = false,
                                newsFeedProbeError = "Could not save feed URL."
                            )
                        }
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isProbingNewsFeed = false,
                            newsFeedProbeError = err.message ?: "Unable to verify RSS/Atom feed."
                        )
                    }
                }
            )
        }
    }

    fun deleteCustomNewsFeed(id: String) {
        viewModelScope.launch {
            repository.deleteCustomNewsFeedSource(id)
            newsFeedService.clearCache()
            showMessage("Removed custom feed")
            if (_uiState.value.preferences.startPageShowNews) {
                refreshNewsFeed(forceRefresh = true)
            }
        }
    }

    fun toggleNewsCategoryEnabled(category: NewsCategory, enabled: Boolean) {
        val currentState = _uiState.value
        val currentDisabled = currentState.preferences.newsDisabledCategories
        val builtInTopics = NewsCategory.entries.filter { it != NewsCategory.CUSTOM }
        if (!enabled && category != NewsCategory.CUSTOM) {
            val remainingBuiltIn = builtInTopics.count { it != category && it.name !in currentDisabled }
            val hasCustomEnabled = currentState.newsFeedSources.any {
                it.isEnabled && it.categoryName == NewsCategory.CUSTOM.name
            } && NewsCategory.CUSTOM.name !in currentDisabled
            if (remainingBuiltIn == 0 && !hasCustomEnabled) {
                showMessage("Keep at least one topic enabled")
                return
            }
        }
        val nextDisabled = if (enabled) currentDisabled - category.name else currentDisabled + category.name
        updatePreferences { it.copy(newsDisabledCategories = nextDisabled) }
        if (!enabled && currentState.selectedNewsCategory == category) {
            val fallback = NewsCategory.entries.firstOrNull {
                it != category && it != NewsCategory.CUSTOM && it.name !in nextDisabled
            } ?: NewsCategory.TOP_STORIES
            _uiState.update { it.copy(selectedNewsCategory = fallback) }
            refreshNewsFeed(forceRefresh = false)
        }
    }

    fun muteNewsSource(sourceName: String) {
        val clean = sourceName.trim()
        if (clean.isBlank()) return
        val nextMuted = _uiState.value.preferences.newsMutedSources + clean
        updatePreferences { it.copy(newsMutedSources = nextMuted) }
        _uiState.update { state ->
            state.copy(
                newsArticles = NewsFeedService.filterAndMergeArticles(
                    rawArticles = state.newsArticles,
                    mutedSources = nextMuted,
                    mutedKeywords = state.preferences.newsMutedKeywords
                )
            )
        }
        showMessage("Muted \"$clean\" from news feed")
    }

    fun unmuteNewsSource(sourceName: String) {
        val nextMuted = _uiState.value.preferences.newsMutedSources - sourceName
        updatePreferences { it.copy(newsMutedSources = nextMuted) }
        refreshNewsFeed(forceRefresh = false)
    }

    fun addMutedNewsKeyword(keyword: String) {
        val clean = keyword.trim()
        if (clean.length < 2) {
            showMessage("Enter at least 2 characters")
            return
        }
        val nextKeywords = _uiState.value.preferences.newsMutedKeywords + clean
        updatePreferences { it.copy(newsMutedKeywords = nextKeywords) }
        _uiState.update { state ->
            state.copy(
                newsArticles = NewsFeedService.filterAndMergeArticles(
                    rawArticles = state.newsArticles,
                    mutedSources = state.preferences.newsMutedSources,
                    mutedKeywords = nextKeywords
                )
            )
        }
        showMessage("Hiding stories containing \"$clean\"")
    }

    fun removeMutedNewsKeyword(keyword: String) {
        val nextKeywords = _uiState.value.preferences.newsMutedKeywords - keyword
        updatePreferences { it.copy(newsMutedKeywords = nextKeywords) }
        refreshNewsFeed(forceRefresh = false)
    }

    fun resetNewsFeedManagerToDefaults() {
        viewModelScope.launch {
            repository.resetNewsFeedSourcesToDefaults()
            updatePreferences {
                it.copy(
                    startPageShowNews = true,
                    newsCardStyle = com.fevro.browser.data.NewsCardStyle.MAGAZINE,
                    newsShowThumbnails = true,
                    newsDisabledCategories = emptySet(),
                    newsMutedSources = emptySet(),
                    newsMutedKeywords = emptySet()
                )
            }
            newsFeedService.clearCache()
            _uiState.update { it.copy(selectedNewsCategory = NewsCategory.TOP_STORIES) }
            refreshNewsFeed(forceRefresh = true)
            showMessage("News feed reset to defaults")
        }
    }

    private fun observeLocalStores() {
        viewModelScope.launch {
            repository.preferencesFlow.collect { prefs ->
                val prevShowNews = _uiState.value.preferences.startPageShowNews
                shieldEngine.updatePreferences(prefs)
                sessionManager.updatePreferences(prefs)
                downloadEngine.updatePreferences(prefs)
                val consented = !requiresPrivacyConsentPopup() ||
                    prefs.hasAcceptedPrivacyPolicy ||
                    com.fevro.browser.ui.components.PrivacyConsentStore.isAccepted(getApplication())
                if (prefs.hasAcceptedPrivacyPolicy && !com.fevro.browser.ui.components.PrivacyConsentStore.isAccepted(getApplication())) {
                    com.fevro.browser.ui.components.PrivacyConsentStore.markAccepted(getApplication())
                }
                val isChinaRegion = com.fevro.browser.data.RegionDetector.isChinaMainland
                analyticsTracker.setAnalyticsCollectionEnabled(consented && !isChinaRegion)
                com.fevro.browser.autofill.AutofillPolicyStore.sync(
                    getApplication(),
                    passwordManagerEnabled = prefs.passwordManagerEnabled,
                    autoPromptSavePasswords = prefs.autoPromptSavePasswords
                )
                CrashReportManager.setEnabled(prefs.crashReportingEnabled)
                if (prefs.crashReportingEnabled &&
                    prefs.autoSendCrashReports &&
                    prefs.privacyLevel != PrivacyLevel.PARANOID &&
                    _uiState.value.isOnline
                ) {
                    autoSendPendingCrashReports()
                }
                val wasPreferencesLoaded = _uiState.value.hasLoadedPreferences
                _uiState.update { state ->
                    val nextState = state.copy(
                        hasLoadedPreferences = true,
                        preferences = prefs,
                        activeRuleCount = shieldEngine.activeRuleCount(),
                        mostVisitedSites = computeMostVisitedSites(
                            history = state.history,
                            dismissedHosts = prefs.dismissedMostVisitedHosts,
                            searchEngines = state.searchEngines
                        )
                    )
                    nextState.copy(
                        autofillMatchesForActiveTab = if (prefs.passwordManagerEnabled) {
                            nextState.autofillMatchesForActiveTab
                        } else {
                            emptyList()
                        }
                    )
                }
                if (!wasPreferencesLoaded) {
                    if (prefs.defaultBrowserPromptFirstSeenAtMs <= 0L) {
                        val nowMs = System.currentTimeMillis()
                        updatePreferences { current ->
                            if (current.defaultBrowserPromptFirstSeenAtMs > 0L) current
                            else current.copy(defaultBrowserPromptFirstSeenAtMs = nowMs)
                        }
                    }
                    if (consented && !isChinaRegion) {
                        runCatching { analyticsTracker.recordForegroundResume() }
                        if (com.fevro.browser.data.RegionDetector.isAutoDetectionEnabled) {
                            runChinaNetworkFallbackProbeIfNeeded()
                        }
                    }
                    if (consented && prefs.hasCompletedOnboarding) {
                        sessionManager.prewarm()
                    }
                }
                if (consented && !prevShowNews && prefs.startPageShowNews && _uiState.value.newsArticles.isEmpty()) {
                    refreshNewsFeed(forceRefresh = false)
                }
            }
        }
        viewModelScope.launch {
            repository.bookmarksFlow.collect { list ->
                _uiState.update { it.copy(bookmarks = list) }
            }
        }
        viewModelScope.launch {
            repository.speedDialsFlow.collect { list ->
                _uiState.update { it.copy(speedDials = list) }
            }
        }
        viewModelScope.launch {
            repository.historyFlow.collect { list ->
                _uiState.update { state ->
                    state.copy(
                        history = list,
                        mostVisitedSites = computeMostVisitedSites(
                            history = list,
                            dismissedHosts = state.preferences.dismissedMostVisitedHosts,
                            searchEngines = state.searchEngines
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.downloadsFlow.collect { list ->
                _uiState.update { it.copy(downloads = list) }
            }
        }
        viewModelScope.launch {
            downloadEngine.liveSpeedById.collect { speeds ->
                _uiState.update { it.copy(downloadSpeedsById = speeds) }
            }
        }
        viewModelScope.launch {
            repository.filterSubscriptionsFlow.collect { subs ->
                _uiState.update { it.copy(filterSubscriptions = subs) }
            }
        }
        viewModelScope.launch {
            repository.activeBlockedDomainsFlow.collect { domains ->
                shieldEngine.updateDynamicDomains(domains)
                _uiState.update { it.copy(activeRuleCount = shieldEngine.activeRuleCount()) }
            }
        }
        viewModelScope.launch {
            repository.userCustomRulesFlow.collect { rules ->
                _uiState.update { it.copy(userCustomFilterRules = rules) }
            }
        }
        viewModelScope.launch {
            repository.allowlistFlow.collect { hosts ->
                shieldEngine.updateAllowlist(hosts.map { it.host })
                _uiState.update { it.copy(allowlistedHosts = hosts) }
            }
        }
        viewModelScope.launch {
            repository.siteTrackerStatsFlow.collect { stats ->
                _uiState.update { it.copy(siteTrackerStats = stats) }
            }
        }
        viewModelScope.launch {
            repository.siteTrackerExceptionsFlow.collect { exceptions ->
                val grouped = exceptions.groupBy { it.siteHost }
                    .mapValues { (_, list) -> list.associate { it.trackerHost to it.allowTracker } }
                shieldEngine.updateSiteTrackerExceptions(grouped)
                _uiState.update { it.copy(siteTrackerExceptions = exceptions) }
            }
        }
        viewModelScope.launch {
            repository.newsFeedSourcesFlow.collect { sources ->
                _uiState.update { state ->
                    val nextState = state.copy(newsFeedSources = sources)
                    val enabledCats = nextState.enabledNewsCategories
                    if (nextState.selectedNewsCategory !in enabledCats) {
                        nextState.copy(selectedNewsCategory = enabledCats.first())
                    } else {
                        nextState
                    }
                }
            }
        }
        viewModelScope.launch {
            repository.allSearchEnginesFlow.collect { engines ->
                _uiState.update { state ->
                    state.copy(
                        searchEngines = engines,
                        mostVisitedSites = computeMostVisitedSites(
                            history = state.history,
                            dismissedHosts = state.preferences.dismissedMostVisitedHosts,
                            searchEngines = engines
                        )
                    )
                }
            }
        }
        viewModelScope.launch {
            repository.mostSearchedFlow.collect { queries ->
                _uiState.update { it.copy(mostSearchedQueries = queries) }
            }
        }
        viewModelScope.launch {
            passwordStore.credentialsFlow.collect { creds ->
                _uiState.update { state ->
                    val credIds = creds.mapTo(HashSet()) { it.id }
                    state.copy(
                        savedCredentials = creds,
                        autofillMatchesForActiveTab = state.autofillMatchesForActiveTab.filter { it.id in credIds }
                    )
                }
            }
        }
        viewModelScope.launch {
            passwordStore.neverSaveHostsFlow.collect { hosts ->
                _uiState.update { it.copy(neverSavePasswordHosts = hosts) }
            }
        }
        viewModelScope.launch {
            passwordStore.vaultErrorFlow.collect { err ->
                _uiState.update { it.copy(passwordVaultError = err) }
            }
        }
        viewModelScope.launch {
            passwordStore.isVaultCorruptedFlow.collect { corrupted ->
                _uiState.update { it.copy(isPasswordVaultCorrupted = corrupted) }
            }
        }
        viewModelScope.launch {
            feedbackStore.entriesFlow.collect { entries ->
                _uiState.update { it.copy(feedbackEntries = entries) }
            }
        }
        viewModelScope.launch {
            CrashReportManager.reportsFlow.collect { reports ->
                _uiState.update { it.copy(crashReports = reports) }
            }
        }
        viewModelScope.launch {
            CrashReportManager.pendingRecoveryReport.collect { pending ->
                _uiState.update { it.copy(pendingCrashRecoveryReport = pending) }
            }
        }
        viewModelScope.launch {
            repository.sitePermissionsFlow.collect { list ->
                val map = list.associateBy { it.host }
                sessionManager.updateSitePermissions(map)
                _uiState.update { it.copy(sitePermissionsByHost = map) }
            }
        }
        viewModelScope.launch {
            repository.readingListFlow.collect { list ->
                _uiState.update { it.copy(readingList = list) }
            }
        }
        viewModelScope.launch {
            readerTtsController.state.collect { ttsState ->
                _uiState.update { it.copy(readerTtsState = ttsState) }
            }
        }
    }

    // --- Navigation & Omnibox ---

    fun openOmnibox() {
        val activeUrl = _uiState.value.activeTab?.url.orEmpty()
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.OMNIBOX_SEARCH,
                activeSheet = ActiveBottomSheet.NONE,
                omniboxQuery = activeUrl,
                isChromeVisible = true
            )
        }
        refreshOmniboxSuggestions(activeUrl)
    }

    fun onOmniboxQueryChange(query: String, engineId: String? = null) {
        _uiState.update { it.copy(omniboxQuery = query) }
        refreshOmniboxSuggestions(query, engineId)
    }

    private fun refreshOmniboxSuggestions(rawQuery: String, overrideEngineId: String? = null) {
        autocompleteJob?.cancel()
        remoteSuggestJob?.cancel()
        val trimmed = rawQuery.trim()
        val instantMath = OmniboxMathEvaluator.evaluate(trimmed)
        if (trimmed.isEmpty()) {
            val topBookmarks = _uiState.value.bookmarks.take(5).map {
                OmniboxSuggestion(it.title, it.url, kind = SuggestionKind.BOOKMARK)
            }
            _uiState.update {
                it.copy(
                    omniboxSuggestions = topBookmarks,
                    omniboxInlineCompletion = null,
                    isLoadingRemoteSuggestions = false,
                    omniboxInstantAnswer = null,
                    matchingOpenTabs = emptyList()
                )
            }
            return
        }

        autocompleteJob = viewModelScope.launch {
            delay(45)
            val state = _uiState.value
            val targetEngine = overrideEngineId?.let { id ->
                state.searchEngines.firstOrNull { it.id == id }
            } ?: state.activeSearchEngine

            val isIncognito = state.activeTab?.isIncognito == true
            val historyMatches = if (isIncognito) emptyList() else repository.searchHistory(trimmed)
            val mostSearchedForQuery = if (isIncognito) emptyList() else state.mostSearchedQueries
            val rankedLocal = OmniboxSuggestionRanker.rank(
                rawQuery = trimmed,
                openTabs = state.tabs.filterNot { it.isArchived },
                activeTabId = state.activeTabId,
                bookmarks = state.bookmarks,
                history = historyMatches,
                mostSearched = mostSearchedForQuery,
                remoteSuggestions = emptyList(),
                searchEngineName = targetEngine.name
            )

            val shouldFetchRemote = !isIncognito &&
                state.preferences.searchSuggestionsEnabled &&
                SearchSuggestionService.shouldFetchRemoteSuggestions(trimmed)

            _uiState.update {
                it.copy(
                    omniboxSuggestions = rankedLocal.suggestions,
                    omniboxInlineCompletion = rankedLocal.inlineCompletion,
                    isLoadingRemoteSuggestions = shouldFetchRemote,
                    omniboxInstantAnswer = instantMath,
                    matchingOpenTabs = emptyList()
                )
            }

            if (shouldFetchRemote) {
                remoteSuggestJob = viewModelScope.launch {
                    delay(140)
                    val remoteTerms = searchSuggestionService.fetchSuggestions(
                        query = trimmed,
                        engineId = targetEngine.id,
                        maxResults = 6
                    )
                    if (_uiState.value.omniboxQuery.trim() != trimmed) return@launch

                    val currentState = _uiState.value
                    val rankedMerged = OmniboxSuggestionRanker.rank(
                        rawQuery = trimmed,
                        openTabs = currentState.tabs.filterNot { it.isArchived },
                        activeTabId = currentState.activeTabId,
                        bookmarks = currentState.bookmarks,
                        history = historyMatches,
                        mostSearched = if (isIncognito) emptyList() else currentState.mostSearchedQueries,
                        remoteSuggestions = remoteTerms,
                        searchEngineName = targetEngine.name
                    )

                    _uiState.update { current ->
                        if (current.omniboxQuery.trim() != trimmed) current
                        else current.copy(
                            omniboxSuggestions = rankedMerged.suggestions,
                            omniboxInlineCompletion = rankedMerged.inlineCompletion,
                            isLoadingRemoteSuggestions = false
                        )
                    }
                }
            }
        }
    }

    fun onAppForegrounded() {
        if (isAnalyticsAllowedNow()) {
            analyticsTracker.recordForegroundResume()
        }
        refreshDefaultBrowserStatus()
        if (isSessionRestored) {
            autoArchiveStaleTabs()
            runAutoMemorySaverPass()
        }
    }

    fun onSystemUiModeChanged() {
        sessionManager.refreshThemeForCurrentPreferences()
    }

    fun onMemoryPressure(level: Int) {
        sessionManager.trimInactiveWebViews(level)
        val protectedIds = protectedMemoryTabIds(_uiState.value)
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (!tab.isStartPage && !tab.isArchived && tab.id !in protectedIds && !sessionManager.hasWebView(tab.id)) {
                        tab.copy(isSleeping = true, isLoading = false)
                    } else {
                        tab
                    }
                },
                activeWebViewPoolCount = sessionManager.activePoolCount()
            )
        }
    }

    fun refreshDefaultBrowserStatus() {
        val isDefault = DefaultBrowserHelper.isDefaultBrowser(getApplication())
        val nowMs = System.currentTimeMillis()
        _uiState.update { state ->
            state.copy(
                isDefaultBrowser = isDefault,
                defaultBrowserPromptCheckTimeMs = nowMs
            )
        }
    }

    fun onDefaultBrowserRequestResult() {
        val wasDefault = _uiState.value.isDefaultBrowser
        val isNowDefault = DefaultBrowserHelper.isDefaultBrowser(getApplication())
        _uiState.update {
            it.copy(
                isDefaultBrowser = isNowDefault,
                defaultBrowserBannerActiveThisSession = if (isNowDefault) false else it.defaultBrowserBannerActiveThisSession
            )
        }
        if (isNowDefault && !wasDefault) {
            analyticsTracker.recordFeatureUsed("default_browser_set", isIncognito = _uiState.value.activeTab?.isIncognito == true)
            showMessage("Fevro is now your default browser")
        }
    }

    fun recordDefaultBrowserBannerShown() {
        val state = _uiState.value
        if (state.defaultBrowserBannerActiveThisSession || state.defaultBrowserBannerAutoDismissed) {
            return
        }
        val nowMs = System.currentTimeMillis()
        val eligible = DefaultBrowserPromptPolicy.shouldShow(
            isDefaultBrowser = state.isDefaultBrowser,
            promptDismissed = state.preferences.defaultBrowserPromptDismissed,
            autoDismissedThisSession = state.defaultBrowserBannerAutoDismissed,
            activeThisSession = false,
            hasCompletedOnboarding = state.preferences.hasCompletedOnboarding,
            isIncognito = state.activeTab?.isIncognito == true,
            totalSessions = state.totalSessions,
            totalPagesVisited = state.totalPagesVisited,
            firstSeenAtMs = state.preferences.defaultBrowserPromptFirstSeenAtMs,
            lastShownAtMs = state.preferences.defaultBrowserPromptLastShownAtMs,
            shownCount = state.preferences.defaultBrowserPromptShownCount,
            nowMs = nowMs
        )
        if (!eligible) return
        _uiState.update {
            it.copy(
                defaultBrowserBannerActiveThisSession = true,
                defaultBrowserPromptCheckTimeMs = nowMs
            )
        }
        updatePreferences { current ->
            current.copy(
                defaultBrowserPromptLastShownAtMs = nowMs,
                defaultBrowserPromptShownCount = current.defaultBrowserPromptShownCount + 1
            )
        }
    }

    fun dismissDefaultBrowserPrompt() {
        analyticsTracker.recordFeatureUsed("default_browser_dismissed", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        _uiState.update {
            it.copy(
                defaultBrowserBannerAutoDismissed = true,
                defaultBrowserBannerActiveThisSession = false
            )
        }
        updatePreferences { it.copy(defaultBrowserPromptDismissed = true) }
    }

    fun autoDismissDefaultBrowserBannerForSession() {
        _uiState.update {
            it.copy(
                defaultBrowserBannerAutoDismissed = true,
                defaultBrowserBannerActiveThisSession = false
            )
        }
    }

    fun pinActiveSiteToHomeScreen(context: Context) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.url.isBlank()) {
            showMessage("Open a website first to add it to your Home Screen")
            return
        }
        val result = com.fevro.browser.engine.HomeScreenShortcutHelper.pinWebsiteToHomeScreen(
            context = context,
            rawUrl = tab.url,
            rawTitle = tab.title
        )
        when (result) {
            com.fevro.browser.engine.HomeScreenShortcutHelper.PinResult.REQUESTED -> {
                analyticsTracker.recordFeatureUsed("pin_to_home_screen", isIncognito = tab.isIncognito)
                showMessage("Shortcut sent to Home Screen")
            }
            com.fevro.browser.engine.HomeScreenShortcutHelper.PinResult.UNSUPPORTED -> {
                showMessage("Your launcher does not support pinned shortcuts")
            }
            com.fevro.browser.engine.HomeScreenShortcutHelper.PinResult.INVALID_URL -> {
                showMessage("Only web pages can be added to the Home Screen")
            }
        }
    }

    fun getCookiesForActiveSite(): List<SiteCookieEntry> {
        val tab = _uiState.value.activeTab ?: return emptyList()
        if (tab.isStartPage || tab.url.isBlank()) return emptyList()
        return sessionManager.getCookiesForSite(tab.url)
    }

    fun deleteCookieForActiveSite(cookieName: String) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.url.isBlank()) return
        sessionManager.deleteCookieForSite(tab.url, cookieName)
        showMessage("Deleted cookie \"$cookieName\"")
    }

    fun clearCookiesForActiveSite() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.url.isBlank()) return
        sessionManager.clearCookiesForSite(tab.url)
        showMessage("Cleared cookies for ${tab.displayHost}")
    }

    fun openPdfInViewer(uriString: String, title: String) {
        if (uriString.isBlank()) return
        analyticsTracker.recordFeatureUsed("in_app_pdf_viewer", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        _uiState.update {
            it.copy(
                activePdfViewer = PdfViewerPayload(
                    uriString = uriString,
                    title = title.ifBlank { "PDF Document" }
                ),
                activeOverlay = ActiveOverlay.PDF_VIEWER
            )
        }
    }

    fun closePdfViewer() {
        _uiState.update {
            it.copy(
                activePdfViewer = null,
                activeOverlay = if (it.activeOverlay == ActiveOverlay.PDF_VIEWER) ActiveOverlay.NONE else it.activeOverlay
            )
        }
    }

    fun recordScreenView(screenName: String) {
        val isIncognito = _uiState.value.activeTab?.isIncognito == true
        CrashReportManager.setLastScreenContext(if (isIncognito) "incognito" else screenName)
        analyticsTracker.recordScreenView(screenName, isIncognito = isIncognito)
    }

    fun recordOptionUsed(option: String, section: String = "menu") {
        val isIncognito = _uiState.value.activeTab?.isIncognito == true
        analyticsTracker.recordOptionUsed(option, section, isIncognito = isIncognito)
    }

    fun setAppLanguage(language: AppLanguage) {
        analyticsTracker.recordFeatureUsed("language_${language.tag}", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        updatePreferences { it.copy(appLanguageTag = language.tag) }
        val label = if (language == AppLanguage.SYSTEM) language.nativeName else "${language.nativeName} (${language.englishName})"
        showMessage(label)
    }

    fun submitOmnibox(input: String, overrideEngineId: String? = null) {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return
        val state = _uiState.value
        val hasScheme = trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)
        val looksLikeDomain = !trimmed.contains(" ") &&
            (trimmed.contains(".") || trimmed.startsWith("localhost", true))
        if (!hasScheme && !looksLikeDomain) {
            val engine = if (overrideEngineId != null) {
                state.searchEngines.firstOrNull { it.id == overrideEngineId } ?: state.activeSearchEngine
            } else {
                state.activeSearchEngine
            }
            val isIncognito = state.activeTab?.isIncognito == true
            analyticsTracker.recordSearch(engine.id, isIncognito)
            if (!isIncognito) {
                viewModelScope.launch { repository.recordSearchQuery(trimmed) }
            }
        }
        val resolvedUrl = resolveInputToUrl(trimmed, overrideEngineId)
        navigateActiveTab(resolvedUrl)
    }

    fun deleteMostSearchedQuery(normalizedQuery: String) {
        viewModelScope.launch { repository.deleteSearchQuery(normalizedQuery) }
    }

    fun clearMostSearchedQueries() {
        viewModelScope.launch { repository.clearSearchHistory() }
        showMessage("Cleared search history")
    }

    fun resolveInputToUrl(input: String, overrideEngineId: String? = null): String {
        val state = _uiState.value
        val trimmed = input.trim()
        val hasScheme = trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)
        val looksLikeDomain = !trimmed.contains(" ") &&
            (trimmed.contains(".") || trimmed.startsWith("localhost", true))

        if (hasScheme) {
            // Preserve explicit http:// scheme here so WebViewSessionManager.maybeUpgradeToHttps
            // handles HTTPS-First upgrades consistently, tracks auto-upgraded hosts, and allows
            // automatic HTTP fallback if the site does not support HTTPS.
            return trimmed
        }
        if (state.preferences.searchBangsEnabled && overrideEngineId == null) {
            OmniboxBangsEngine.parseBangQuery(trimmed)?.let { bangMatch ->
                return bangMatch.resolvedUrl
            }
        }
        if (looksLikeDomain) {
            val candidateHost = SwiftShieldEngine.normalizeHost("https://$trimmed")
            return if (SecureDnsResolver.isPrivateOrInternalHost(candidateHost)) {
                "http://$trimmed"
            } else {
                "https://$trimmed"
            }
        }
        val engine = if (overrideEngineId != null) {
            state.searchEngines.firstOrNull { it.id == overrideEngineId } ?: state.activeSearchEngine
        } else {
            state.activeSearchEngine
        }
        return engine.buildQueryUrl(trimmed)
    }

    fun navigateActiveTab(url: String) {
        val tab = _uiState.value.activeTab ?: return
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", true) && !trimmed.startsWith("https://", true)) {
            return
        }
        val sanitized = shieldEngine.sanitizeTrackingParameters(trimmed)
        val targetUrl = sanitized.cleanUrl
        if (sanitized.strippedCount > 0) {
            recordBlockedTelemetry(sanitized.strippedCount.toLong())
        }
        _uiState.update { state ->
            val updated = state.copy(
                activeOverlay = ActiveOverlay.NONE,
                activeSheet = ActiveBottomSheet.NONE,
                isChromeVisible = true,
                isViewportAtTop = true,
                findInPage = FindInPageState(),
                autofillBannerDismissedForHost = null,
                tabs = state.tabs.map {
                    if (it.id == tab.id) {
                        it.copy(
                            url = targetUrl,
                            isLoading = true,
                            progress = 10,
                            blockedCount = 0,
                            blockedHosts = emptyMap(),
                            trackerRecords = emptyMap(),
                            recentTrackerLog = emptyList(),
                            strippedParamsCount = sanitized.strippedCount,
                            popupsBlockedCount = 0,
                            hasError = false,
                            errorDescription = "",
                            errorCode = 0,
                            isOfflineError = false,
                            isSecurityBlocked = false,
                            securityBlockTitle = "",
                            canFallbackToHttp = false,
                            isSafeBrowsingWarning = false,
                            safeBrowsingThreatBadge = "",
                            safeBrowsingUrl = "",
                            isReaderEligible = false
                        )
                    } else it
                }
            )
            updated.copy(autofillMatchesForActiveTab = emptyList())
        }
        sessionManager.loadUrl(
            tabId = tab.id,
            url = targetUrl,
            isIncognito = tab.isIncognito,
            isDesktopMode = tab.isDesktopMode,
            textZoomPercent = tab.textZoomPercent
        )
    }

    fun openLocalHtmlContent(title: String, html: String) {
        val tab = _uiState.value.activeTab ?: return
        val safeTitle = title.ifBlank { "Local Document" }.take(120)
        _uiState.update { state ->
            state.copy(
                activeOverlay = ActiveOverlay.NONE,
                activeSheet = ActiveBottomSheet.NONE,
                isChromeVisible = true,
                isViewportAtTop = true,
                findInPage = FindInPageState(),
                autofillMatchesForActiveTab = emptyList(),
                autofillBannerDismissedForHost = null,
                tabs = state.tabs.map {
                    if (it.id == tab.id) {
                        it.copy(
                            url = "about:local-html",
                            title = safeTitle,
                            isLoading = true,
                            progress = 20,
                            hasError = false,
                            errorDescription = "",
                            errorCode = 0,
                            isOfflineError = false,
                            isSecurityBlocked = false,
                            securityBlockTitle = "",
                            canFallbackToHttp = false,
                            isSafeBrowsingWarning = false,
                            safeBrowsingThreatBadge = "",
                            safeBrowsingUrl = "",
                            isReaderEligible = false
                        )
                    } else it
                }
            )
        }
        sessionManager.loadLocalHtml(
            tabId = tab.id,
            isIncognito = tab.isIncognito,
            isDesktopMode = tab.isDesktopMode,
            textZoomPercent = tab.textZoomPercent,
            html = html
        )
    }

    fun shouldEnterPictureInPicture(): Boolean {
        val state = _uiState.value
        return evaluatePipEligibility(
            activeTab = state.activeTab,
            activeOverlay = state.activeOverlay,
            hasFullscreenView = _fullscreenCustomView.value != null,
            activeMediaTabId = state.activeMediaTabId,
            isWebMediaPlaying = state.isWebMediaPlaying,
            isWebVideoPlaying = state.isWebVideoPlaying
        )
    }

    fun getSafePipAspectRatio(): Pair<Int, Int> {
        val state = _uiState.value
        val activeTabId = state.activeTabId
        return if (state.activeMediaTabId == activeTabId && state.activeVideoWidth > 0 && state.activeVideoHeight > 0) {
            computeSafePipAspectRatio(state.activeVideoWidth, state.activeVideoHeight)
        } else {
            16 to 9
        }
    }

    private fun clearMediaStateForTab(tabId: String) {
        sessionManager.clearMediaStateForTab(tabId)
        val wasMediaTab = _uiState.value.activeMediaTabId == tabId
        if (wasMediaTab) {
            _uiState.update {
                if (it.activeMediaTabId == tabId) {
                    it.copy(
                        activeMediaTabId = null,
                        activeMediaTitle = "",
                        isWebMediaPlaying = false,
                        isWebVideoPlaying = false,
                        activeVideoWidth = 0,
                        activeVideoHeight = 0
                    )
                } else it
            }
            BrowserMediaHub.stopMedia(getApplication(), BrowserMediaSource.WEB_MEDIA, tabId)
        }
    }

    fun goHome() {
        val tab = _uiState.value.activeTab ?: return
        val customHome = _uiState.value.preferences.customHomepageUrl.trim()
        if (customHome.isNotEmpty() && !tab.isIncognito && _uiState.value.isOnline) {
            navigateActiveTab(resolveInputToUrl(customHome))
            return
        }
        clearMediaStateForTab(tab.id)
        sessionManager.stopLoading(tab.id)
        _uiState.update { state ->
            state.copy(
                activeOverlay = ActiveOverlay.NONE,
                activeSheet = ActiveBottomSheet.NONE,
                isChromeVisible = true,
                isViewportAtTop = true,
                autofillMatchesForActiveTab = emptyList(),
                autofillBannerDismissedForHost = null,
                tabs = state.tabs.map {
                    if (it.id == tab.id) {
                        it.copy(
                            url = "",
                            title = if (it.isIncognito) "Incognito" else "New Tab",
                            isLoading = false,
                            progress = 0,
                            hasError = false,
                            errorDescription = "",
                            errorCode = 0,
                            isOfflineError = false,
                            isSecurityBlocked = false,
                            securityBlockTitle = "",
                            isReaderEligible = false
                        )
                    } else it
                }
            )
        }
    }

    fun goBack(): Boolean {
        val state = _uiState.value
        val tab = state.activeTab ?: return false
        if (!tab.isStartPage && sessionManager.goBack(tab.id)) {
            return true
        }
        // If this tab was opened as a popup / new tab from a parent tab, return directly to the parent tab
        if (state.activeParentTab != null) {
            returnToParentTab(closeCurrentChild = true)
            return true
        }
        if (tab.isStartPage) return false
        // Return cleanly to Start Page when at the root of a tab's navigation stack
        goHome()
        return true
    }

    /**
     * One-tap return from a popup / child tab straight back to the parent tab that opened it.
     */
    fun returnToParentTab(closeCurrentChild: Boolean = true) {
        val state = _uiState.value
        val current = state.activeTab ?: return
        val parent = state.activeParentTab ?: return
        analyticsTracker.recordFeatureUsed(
            "return_to_parent_tab",
            isIncognito = current.isIncognito || parent.isIncognito
        )

        if (!closeCurrentChild) {
            selectTab(parent.id, directionHint = -1)
            return
        }

        sessionManager.destroyTab(current.id)
        val remaining = state.tabs
            .filterNot { it.id == current.id }
            .mapIndexed { idx, tab -> tab.copy(orderIndex = idx) }
        if (current.isIncognito && remaining.none { it.isIncognito }) {
            sessionManager.purgeIncognitoSessionData()
            downloadEngine.purgeIncognitoDownloads()
        }
        val remainingGroupIds = remaining.mapNotNull { it.groupId }.toSet()
        val cleanedGroups = state.tabGroups.filter { it.id in remainingGroupIds }
        val nextFilterId = state.activeTabGroupFilterId?.takeIf { fid -> cleanedGroups.any { it.id == fid } }

        _uiState.update { s ->
            val updated = s.copy(
                tabs = remaining,
                tabGroups = cleanedGroups,
                activeTabId = parent.id,
                activeTabGroupFilterId = nextFilterId,
                activeOverlay = ActiveOverlay.NONE,
                activeSheet = ActiveBottomSheet.NONE,
                findInPage = FindInPageState(),
                autofillBannerDismissedForHost = null,
                tabTransitionDirection = -1,
                isChromeVisible = true
            )
            updated.copy(autofillMatchesForActiveTab = emptyList())
        }
        sessionManager.syncCookiePolicyForActiveTab(parent.isIncognito)
        sessionManager.pauseInactiveTabs(parent.id)
    }

    fun dismissReturnToParentBanner() {
        val tabId = _uiState.value.activeTabId
        if (tabId.isNotBlank()) {
            updateTab(tabId) { it.copy(isPopupReturnDismissed = true) }
        }
    }

    fun goForward() {
        val tab = _uiState.value.activeTab ?: return
        sessionManager.goForward(tab.id)
    }

    fun reloadOrStop() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        if (tab.isLoading) {
            sessionManager.stopLoading(tab.id)
            updateTab(tab.id) { it.copy(isLoading = false, progress = 0) }
        } else {
            reloadActiveTab()
        }
    }

    fun reloadActiveTab() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        val shouldLoadByUrl = tab.hasError && (tab.url.startsWith("http://", true) || tab.url.startsWith("https://", true))
        updateTab(tab.id) {
            it.copy(
                hasError = false,
                errorDescription = "",
                errorCode = 0,
                isOfflineError = false,
                isSecurityBlocked = false,
                securityBlockTitle = "",
                canFallbackToHttp = false,
                isLoading = true,
                progress = 12,
                blockedCount = 0,
                blockedHosts = emptyMap(),
                trackerRecords = emptyMap(),
                recentTrackerLog = emptyList(),
                strippedParamsCount = 0,
                popupsBlockedCount = 0
            )
        }
        if (shouldLoadByUrl) {
            sessionManager.loadUrl(
                tabId = tab.id,
                url = tab.url,
                isIncognito = tab.isIncognito,
                isDesktopMode = tab.isDesktopMode,
                textZoomPercent = tab.textZoomPercent
            )
        } else {
            sessionManager.reload(tab.id)
        }
    }

    fun markClipboardUrlConsumed(url: String) {
        val clean = url.trim()
        if (clean.isEmpty()) return
        val updated = (_uiState.value.consumedClipboardUrls + clean).toList().takeLast(24).toSet()
        if (updated == _uiState.value.consumedClipboardUrls) return
        _uiState.update { it.copy(consumedClipboardUrls = updated) }
        clipboardPrefs.edit().putStringSet("consumed_urls", updated).apply()
    }

    fun openTabHistorySheet() {
        val tab = _uiState.value.activeTab ?: return
        val historyItems = sessionManager.getTabHistory(tab.id)
        if (historyItems.isNotEmpty()) {
            _uiState.update {
                it.copy(
                    tabHistoryEntries = historyItems,
                    activeSheet = ActiveBottomSheet.TAB_HISTORY
                )
            }
        }
    }

    fun navigateToTabHistoryIndex(index: Int) {
        val tab = _uiState.value.activeTab ?: return
        sessionManager.goToHistoryIndex(tab.id, index)
        _uiState.update { it.copy(activeSheet = ActiveBottomSheet.NONE) }
    }

    fun swipeSwitchTab(direction: Int) {
        val state = _uiState.value
        if (!state.preferences.swipeTabsEnabled) return
        val active = state.activeTab ?: return
        val siblings = state.tabs
            .filter {
                it.isIncognito == active.isIncognito &&
                    !it.isArchived &&
                    (active.isIncognito || it.workspaceId == active.workspaceId)
            }
            .sortedWith(compareByDescending<TabSession> { it.isPinned }.thenBy { it.orderIndex })
        if (siblings.size <= 1) return
        val currentIdx = siblings.indexOfFirst { it.id == active.id }
        if (currentIdx == -1) return
        val nextIdx = (currentIdx + direction).coerceIn(0, siblings.lastIndex)
        if (nextIdx != currentIdx) {
            selectTab(siblings[nextIdx].id, directionHint = if (direction >= 0) 1 else -1)
        }
    }

    // --- Tab Management: Switcher, Groups, Drag-and-Drop Reorder, Multi-Select Bulk Close ---

    fun openTabSwitcher(filterGroupId: String? = null) {
        val isIncognito = _uiState.value.activeTab?.isIncognito ?: false
        analyticsTracker.recordFeatureUsed("tab_switcher", isIncognito = isIncognito)
        captureActiveTabThumbnail()
        runAutoMemorySaverPass()
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.TAB_SWITCHER,
                activeSheet = ActiveBottomSheet.NONE,
                tabSwitcherIncognitoSegment = isIncognito,
                activeTabGroupFilterId = filterGroupId,
                tabSearchQuery = "",
                isTabMultiSelectMode = false,
                selectedTabIds = emptySet(),
                isChromeVisible = true,
                activeWebViewPoolCount = sessionManager.activePoolCount()
            )
        }
    }

    fun setAllGroupsCollapsed(isIncognitoSegment: Boolean, collapsed: Boolean) {
        val activeWsId = _uiState.value.activeWorkspaceId
        _uiState.update { state ->
            state.copy(
                tabGroups = state.tabGroups.map { group ->
                    if (group.isIncognito == isIncognitoSegment &&
                        (isIncognitoSegment || group.workspaceId == activeWsId)
                    ) {
                        group.copy(isCollapsed = collapsed)
                    } else {
                        group
                    }
                }
            )
        }
    }

    fun setTabSearchQuery(query: String) {
        _uiState.update { it.copy(tabSearchQuery = query) }
    }

    fun setTabSwitcherSegment(incognito: Boolean) {
        _uiState.update {
            it.copy(
                tabSwitcherIncognitoSegment = incognito,
                activeTabGroupFilterId = null,
                isTabMultiSelectMode = false,
                selectedTabIds = emptySet()
            )
        }
    }

    fun setTabGroupFilter(groupId: String?) {
        _uiState.update { state ->
            val next = if (state.activeTabGroupFilterId == groupId) null else groupId
            state.copy(activeTabGroupFilterId = next)
        }
    }

    fun toggleTabLayoutMode() {
        val next = if (_uiState.value.effectiveTabLayout == TabLayoutMode.GRID) {
            TabLayoutMode.LIST
        } else {
            TabLayoutMode.GRID
        }
        _uiState.update { it.copy(tabLayoutOverride = next) }
        updatePreferences { it.copy(tabLayoutMode = next) }
    }

    fun createNewTab(
        url: String = "",
        isIncognito: Boolean = false,
        groupId: String? = null,
        switchToTab: Boolean = true,
        parentTabId: String? = null
    ): TabSession {
        captureActiveTabThumbnail()
        val state = _uiState.value
        val nextIndex = (state.tabs.maxOfOrNull { it.orderIndex } ?: -1) + 1
        val sanitized = if (url.isNotBlank()) shieldEngine.sanitizeTrackingParameters(url) else null
        val targetUrl = sanitized?.cleanUrl ?: url
        if (!isIncognito && (sanitized?.strippedCount ?: 0) > 0) {
            recordBlockedTelemetry(sanitized!!.strippedCount.toLong())
        }
        val resolvedParentId = parentTabId?.takeIf { pid -> state.tabs.any { it.id == pid } }
        val newTab = TabSession(
            orderIndex = nextIndex,
            groupId = groupId,
            url = targetUrl,
            title = if (targetUrl.isBlank()) (if (isIncognito) "Incognito" else "New Tab") else targetUrl,
            isIncognito = isIncognito,
            isDesktopMode = state.preferences.defaultDesktopMode,
            textZoomPercent = state.preferences.defaultTextZoomPercent,
            strippedParamsCount = sanitized?.strippedCount ?: 0,
            isLoading = targetUrl.isNotBlank(),
            parentTabId = resolvedParentId,
            workspaceId = if (isIncognito) com.fevro.browser.data.BrowserWorkspace.DEFAULT_ID else state.activeWorkspaceId
        )
        analyticsTracker.recordTabOpened(isIncognito = isIncognito, isPopupChild = resolvedParentId != null)
        _uiState.update { s ->
            val updatedTabs = if (s.preferences.tabOpenPosition == TabOpenPosition.NEXT_TO_CURRENT) {
                val activeIdx = s.tabs.indexOfFirst { it.id == s.activeTabId }
                if (activeIdx >= 0 && activeIdx < s.tabs.lastIndex) {
                    val inserted = s.tabs.toMutableList().apply { add(activeIdx + 1, newTab) }
                    inserted.mapIndexed { idx, tab -> tab.copy(orderIndex = idx) }
                } else {
                    s.tabs + newTab
                }
            } else {
                s.tabs + newTab
            }
            s.copy(
                tabs = updatedTabs,
                activeTabId = if (switchToTab) newTab.id else s.activeTabId,
                activeOverlay = if (switchToTab) ActiveOverlay.NONE else s.activeOverlay,
                activeSheet = ActiveBottomSheet.NONE,
                tabSwitcherIncognitoSegment = if (switchToTab) isIncognito else s.tabSwitcherIncognitoSegment,
                tabTransitionDirection = if (switchToTab) {
                    if (resolvedParentId != null) 1 else 0
                } else s.tabTransitionDirection,
                isChromeVisible = true
            )
        }
        if (targetUrl.isNotBlank()) {
            sessionManager.loadUrl(newTab.id, targetUrl, isIncognito, newTab.isDesktopMode, newTab.textZoomPercent)
        }
        if (switchToTab) {
            sessionManager.syncCookiePolicyForActiveTab(isIncognito)
            sessionManager.pauseInactiveTabs(newTab.id)
        }
        return newTab
    }

    fun selectTab(tabId: String, directionHint: Int? = null) {
        captureActiveTabThumbnail()
        var targetIncognito = false
        val previousState = _uiState.value
        val wasTabChanged = previousState.activeTabId != tabId
        val computedDirection = directionHint ?: when {
            previousState.activeOverlay == ActiveOverlay.TAB_SWITCHER -> 0
            else -> {
                val oldIdx = previousState.tabs.indexOfFirst { it.id == previousState.activeTabId }
                val newIdx = previousState.tabs.indexOfFirst { it.id == tabId }
                when {
                    oldIdx == -1 || newIdx == -1 || oldIdx == newIdx -> 0
                    newIdx > oldIdx -> 1
                    else -> -1
                }
            }
        }
        val previousIncognito = previousState.activeTab?.isIncognito == true
        val targetTabIncognito = previousState.tabs.firstOrNull { it.id == tabId }?.isIncognito == true
        if (wasTabChanged) {
            if (previousState.elementZapper.isActive) {
                exitElementZapper()
            }
            if (previousState.autoScroll.isActive) {
                stopAutoScroll()
            }
            analyticsTracker.recordTabSwitched(
                source = if (directionHint != null) "swipe" else "switcher",
                isIncognito = previousIncognito || targetTabIncognito
            )
        }
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            targetIncognito = state.tabs.firstOrNull { it.id == tabId }?.isIncognito ?: false
            val targetWorkspaceId = state.tabs.firstOrNull { it.id == tabId }
                ?.takeIf { !it.isIncognito }
                ?.workspaceId
                ?: state.activeWorkspaceId
            val updated = state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) tab.copy(lastActiveAt = now, isArchived = false, isSleeping = false) else tab
                },
                activeTabId = tabId,
                activeWorkspaceId = targetWorkspaceId,
                activeOverlay = ActiveOverlay.NONE,
                activeSheet = ActiveBottomSheet.NONE,
                isTabMultiSelectMode = false,
                selectedTabIds = emptySet(),
                findInPage = FindInPageState(),
                autofillBannerDismissedForHost = null,
                tabTransitionDirection = computedDirection,
                isChromeVisible = true,
                isViewportAtTop = state.tabs.firstOrNull { it.id == tabId }?.let { target ->
                    if (target.isStartPage) true else sessionManager.isTabScrolledToTop(tabId)
                } ?: true
            )
            updated.copy(autofillMatchesForActiveTab = emptyList())
        }
        runAutoMemorySaverPass()
        val selectedTab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        if (selectedTab != null && !selectedTab.isStartPage && !sessionManager.hasWebView(tabId)) {
            updateTab(tabId) { it.copy(isLoading = true, progress = 10) }
            sessionManager.loadUrl(
                tabId = selectedTab.id,
                url = selectedTab.url,
                isIncognito = selectedTab.isIncognito,
                isDesktopMode = selectedTab.isDesktopMode,
                textZoomPercent = selectedTab.textZoomPercent
            )
        }
        sessionManager.syncCookiePolicyForActiveTab(targetIncognito)
        sessionManager.pauseInactiveTabs(tabId)
    }

    fun closeDuplicateTabs(isIncognitoSegment: Boolean) {
        val state = _uiState.value
        val segmentTabs = state.tabs.filter { it.isIncognito == isIncognitoSegment && !it.isArchived }
        val duplicateIds = LinkedHashSet<String>()
        val groupsByUrl = segmentTabs
            .filter { !it.isStartPage && it.url.isNotBlank() }
            .groupBy { it.url.trim().trimEnd('/').lowercase() }

        groupsByUrl.values.forEach { matching ->
            if (matching.size > 1) {
                val keep = matching.firstOrNull { it.id == state.activeTabId }
                    ?: matching.maxByOrNull { it.lastActiveAt }
                    ?: matching.first()
                matching.forEach { tab ->
                    if (tab.id != keep.id) duplicateIds.add(tab.id)
                }
            }
        }
        if (duplicateIds.isEmpty()) {
            showMessage("No duplicate tabs found")
            return
        }
        closeTabs(duplicateIds)
        showMessage("Closed ${duplicateIds.size} duplicate tab${if (duplicateIds.size == 1) "" else "s"}")
    }

    fun autoArchiveStaleTabs(nowMillis: Long = System.currentTimeMillis()) {
        val period = _uiState.value.preferences.tabAutoArchivePeriod
        val cutoffDuration = period.durationMillis ?: return
        val state = _uiState.value
        val toArchiveIds = state.tabs
            .filter { tab ->
                !tab.isIncognito &&
                    !tab.isArchived &&
                    !tab.isPinned &&
                    !tab.isStartPage &&
                    tab.id != state.activeTabId &&
                    tab.lastActiveAt > 0L &&
                    (nowMillis - tab.lastActiveAt) >= cutoffDuration
            }
            .map { it.id }
            .toSet()

        if (toArchiveIds.isEmpty()) return
        toArchiveIds.forEach { tabId ->
            sessionManager.destroyTab(tabId)
            clearMediaStateForTab(tabId)
        }
        _uiState.update { current ->
            current.copy(
                tabs = current.tabs.map { tab ->
                    if (tab.id in toArchiveIds) tab.copy(isArchived = true) else tab
                }
            )
        }
    }

    fun restoreArchivedTab(tabId: String) {
        val now = System.currentTimeMillis()
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.id == tabId) tab.copy(isArchived = false, lastActiveAt = now) else tab
                }
            )
        }
        selectTab(tabId)
    }

    fun restoreAllArchivedTabs() {
        val now = System.currentTimeMillis()
        val count = _uiState.value.archivedTabs.size
        if (count == 0) return
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { tab ->
                    if (tab.isArchived) tab.copy(isArchived = false, lastActiveAt = now) else tab
                }
            )
        }
        showMessage("Restored $count archived tab${if (count == 1) "" else "s"}")
    }

    fun closeArchivedTab(tabId: String) {
        closeTabs(setOf(tabId))
    }

    fun closeAllArchivedTabs() {
        val archivedIds = _uiState.value.archivedTabs.map { it.id }.toSet()
        if (archivedIds.isEmpty()) return
        closeTabs(archivedIds)
        showMessage("Closed ${archivedIds.size} archived tab${if (archivedIds.size == 1) "" else "s"}")
    }

    fun closeTab(tabId: String) {
        closeTabs(setOf(tabId))
    }

    fun closeTabs(tabIds: Set<String>) {
        if (tabIds.isEmpty()) return
        val state = _uiState.value
        val closing = state.tabs.filter { it.id in tabIds }
        if (closing.isEmpty()) return

        // Never store closed Incognito tabs in the Undo buffer
        closedTabUndoBuffer.clear()
        val restorableClosing = closing.filterNot { it.isIncognito }
        closedTabUndoBuffer.addAll(
            restorableClosing.map {
                ClosedTabRecord(it.url, it.title, it.isIncognito, it.groupId, it.isDesktopMode)
            }
        )

        closing.forEach { closed ->
            cancelAutoRefreshForTab(closed.id)
            sessionManager.destroyTab(closed.id)
            clearMediaStateForTab(closed.id)
        }

        val remaining = state.tabs.filterNot { it.id in tabIds }
            .mapIndexed { idx, tab -> tab.copy(orderIndex = idx) }
            .toMutableList()

        // Purge Incognito session data if all incognito tabs are now closed
        val hadIncognito = closing.any { it.isIncognito }
        if (hadIncognito && remaining.none { it.isIncognito }) {
            sessionManager.purgeIncognitoSessionData()
            downloadEngine.purgeIncognitoDownloads()
        }

        // Always keep at least one normal tab alive
        if (remaining.isEmpty()) {
            remaining.add(
                TabSession(
                    orderIndex = 0,
                    isDesktopMode = state.preferences.defaultDesktopMode,
                    textZoomPercent = state.preferences.defaultTextZoomPercent
                )
            )
        }

        val newActiveId = if (state.activeTabId in tabIds) {
            val activeClosing = closing.firstOrNull { it.id == state.activeTabId } ?: closing.first()
            val parentStillOpen = activeClosing.parentTabId?.takeIf { pid -> remaining.any { it.id == pid } }
            parentStillOpen
                ?: remaining.lastOrNull { it.isIncognito == activeClosing.isIncognito }?.id
                ?: remaining.last().id
        } else {
            state.activeTabId
        }
        val newActiveIsIncognito = remaining.firstOrNull { it.id == newActiveId }?.isIncognito ?: false

        // Clear group filter if the filtered group no longer has tabs
        val remainingGroupIds = remaining.mapNotNull { it.groupId }.toSet()
        val cleanedGroups = state.tabGroups.filter { it.id in remainingGroupIds }
        val nextFilterId = state.activeTabGroupFilterId?.takeIf { fid -> cleanedGroups.any { it.id == fid } }

        val label = if (closing.size == 1) {
            if (closing.first().isIncognito) "Closed private tab & wiped data" else "Closed tab"
        } else {
            "Closed ${closing.size} tabs"
        }
        val nextSplit = if (state.splitScreen.isActive &&
            (state.splitScreen.primaryTabId in tabIds || state.splitScreen.secondaryTabId in tabIds)
        ) {
            SplitScreenState()
        } else {
            state.splitScreen
        }
        _uiState.update {
            it.copy(
                tabs = remaining,
                tabGroups = cleanedGroups,
                activeTabId = newActiveId,
                activeTabGroupFilterId = nextFilterId,
                isTabMultiSelectMode = false,
                selectedTabIds = emptySet(),
                tabTransitionDirection = if (state.activeTabId in tabIds) -1 else it.tabTransitionDirection,
                snackbarMessage = label,
                canUndoClosedTabs = restorableClosing.isNotEmpty(),
                devConsoleEntriesByTab = it.devConsoleEntriesByTab - tabIds,
                devNetworkEntriesByTab = it.devNetworkEntriesByTab - tabIds,
                splitScreen = nextSplit
            )
        }
        sessionManager.syncCookiePolicyForActiveTab(newActiveIsIncognito)
        sessionManager.pauseInactiveTabs(newActiveId, visibleSplitTabIds(nextSplit))
    }

    fun undoCloseTabs() {
        if (closedTabUndoBuffer.isEmpty()) return
        val toRestore = closedTabUndoBuffer.toList()
        closedTabUndoBuffer.clear()
        var lastRestoredId = _uiState.value.activeTabId
        toRestore.forEach { rec ->
            val restored = createNewTab(
                url = rec.url,
                isIncognito = rec.isIncognito,
                groupId = rec.groupId,
                switchToTab = false
            )
            lastRestoredId = restored.id
        }
        _uiState.update {
            it.copy(
                activeTabId = lastRestoredId,
                canUndoClosedTabs = false,
                snackbarMessage = null
            )
        }
    }

    fun reorderTab(fromTabId: String, toTabId: String) {
        if (fromTabId == toTabId) return
        _uiState.update { state ->
            val ordered = state.tabs.sortedBy { it.orderIndex }.toMutableList()
            val fromIndex = ordered.indexOfFirst { it.id == fromTabId }
            val toIndex = ordered.indexOfFirst { it.id == toTabId }
            if (fromIndex == -1 || toIndex == -1) return@update state
            val moved = ordered.removeAt(fromIndex)
            val targetGroupId = ordered.getOrNull(toIndex.coerceAtMost(ordered.lastIndex))?.groupId
            ordered.add(toIndex, moved.copy(groupId = targetGroupId ?: moved.groupId))
            state.copy(tabs = ordered.mapIndexed { idx, tab -> tab.copy(orderIndex = idx) })
        }
    }

    // --- Tab Groups ---

    fun createTabGroup(name: String, color: TabGroupColor, tabIds: Set<String>, isIncognito: Boolean) {
        val cleanName = name.trim().ifBlank { "Category" }
        val targetWorkspaceId = if (isIncognito) {
            com.fevro.browser.data.BrowserWorkspace.DEFAULT_ID
        } else {
            _uiState.value.activeWorkspaceId
        }
        val group = TabGroup(
            name = cleanName,
            color = color,
            isIncognito = isIncognito,
            workspaceId = targetWorkspaceId
        )
        _uiState.update { state ->
            state.copy(
                tabGroups = state.tabGroups + group,
                tabs = state.tabs.map { if (it.id in tabIds) it.copy(groupId = group.id) else it },
                isTabMultiSelectMode = false,
                selectedTabIds = emptySet(),
                snackbarMessage = "Created group \"$cleanName\"",
                canUndoClosedTabs = false
            )
        }
    }

    /**
     * Automatically organizes ungrouped tabs in the current segment & active workspace
     * into color-coded tab groups by registrable site (2+ tabs sharing the same domain, or
     * matching an existing site group).
     */
    fun autoGroupTabsBySite(isIncognitoSegment: Boolean) {
        val state = _uiState.value
        val activeWsId = if (isIncognitoSegment) com.fevro.browser.data.BrowserWorkspace.DEFAULT_ID else state.activeWorkspaceId
        val segmentTabs = state.tabs.filter {
            it.isIncognito == isIncognitoSegment &&
                !it.isArchived &&
                !it.isStartPage &&
                (isIncognitoSegment || it.workspaceId == activeWsId)
        }
        if (segmentTabs.isEmpty()) {
            showMessage("No open web tabs to auto-group")
            return
        }

        fun extractSiteGroupName(url: String): String {
            val host = SwiftShieldEngine.normalizeHost(url)
            if (host.isBlank()) return ""
            val parts = host.split('.').filter { it.isNotBlank() }
            val core = when {
                parts.size >= 3 && "${parts[parts.size - 2]}.${parts.last()}" in setOf("co.uk", "co.in", "com.au", "co.jp") ->
                    parts[parts.size - 3]
                parts.size >= 2 -> parts[parts.size - 2]
                else -> parts.first()
            }
            return core.replaceFirstChar { it.uppercase() }
        }

        val existingGroupsByLowerName = state.tabGroups
            .filter { it.isIncognito == isIncognitoSegment && (isIncognitoSegment || it.workspaceId == activeWsId) }
            .associateBy { it.name.lowercase() }

        val ungroupedBySite = segmentTabs
            .filter { it.groupId == null }
            .groupBy { extractSiteGroupName(it.url) }
            .filterKeys { it.isNotBlank() }

        val newGroups = mutableListOf<TabGroup>()
        val assignments = mutableMapOf<String, String>()
        val palette = TabGroupColor.entries
        var colorCursor = state.tabGroups.size

        ungroupedBySite.forEach { (siteName, siteTabs) ->
            val existing = existingGroupsByLowerName[siteName.lowercase()]
            if (existing != null) {
                siteTabs.forEach { assignments[it.id] = existing.id }
            } else if (siteTabs.size >= 2) {
                val color = palette[(colorCursor++) % palette.size]
                val group = TabGroup(
                    name = siteName,
                    color = color,
                    isIncognito = isIncognitoSegment,
                    workspaceId = activeWsId
                )
                newGroups.add(group)
                siteTabs.forEach { assignments[it.id] = group.id }
            }
        }

        if (assignments.isEmpty()) {
            showMessage("Open 2 or more tabs from the same site to auto-group")
            return
        }

        _uiState.update { cur ->
            cur.copy(
                tabGroups = cur.tabGroups + newGroups,
                tabs = cur.tabs.map { tab ->
                    val targetGroup = assignments[tab.id]
                    if (targetGroup != null) tab.copy(groupId = targetGroup) else tab
                },
                snackbarMessage = "Auto-grouped ${assignments.size} tabs into ${newGroups.size.coerceAtLeast(1)} site group${if (newGroups.size == 1) "" else "s"}",
                canUndoClosedTabs = false
            )
        }
    }

    fun applyPrivacyLevel(level: PrivacyLevel) {
        updatePreferences { prefs ->
            when (level) {
                PrivacyLevel.STANDARD -> prefs.copy(
                    privacyLevel = PrivacyLevel.STANDARD,
                    shieldEnabledGlobally = true,
                    cosmeticBlockingEnabled = true,
                    stripTrackingParamsEnabled = true,
                    blockPopupsAndRedirects = true,
                    blockAds = true,
                    blockTrackers = false,
                    blockSocial = false,
                    blockAnnoyances = true,
                    httpsOnlyMode = true,
                    blockThirdPartyCookies = false,
                    sendDoNotTrack = true,
                    sendGlobalPrivacyControl = true,
                    enableWebRtcProtection = false,
                    enableAntiFingerprinting = false,
                    mixedContentPolicy = MixedContentPolicy.COMPATIBILITY,
                    secureDnsProvider = SecureDnsProvider.SYSTEM,
                    clearCacheOnExit = false
                )
                PrivacyLevel.STRICT -> prefs.copy(
                    privacyLevel = PrivacyLevel.STRICT,
                    shieldEnabledGlobally = true,
                    cosmeticBlockingEnabled = true,
                    stripTrackingParamsEnabled = true,
                    blockPopupsAndRedirects = true,
                    blockAds = true,
                    blockTrackers = true,
                    blockSocial = true,
                    blockAnnoyances = true,
                    httpsOnlyMode = true,
                    blockThirdPartyCookies = true,
                    sendDoNotTrack = true,
                    sendGlobalPrivacyControl = true,
                    enableWebRtcProtection = true,
                    enableAntiFingerprinting = true,
                    mixedContentPolicy = MixedContentPolicy.NEVER_ALLOW,
                    secureDnsProvider = if (com.fevro.browser.data.RegionDetector.isChinaMainland) {
                        SecureDnsProvider.SYSTEM
                    } else {
                        SecureDnsProvider.CLOUDFLARE
                    },
                    clearCacheOnExit = false
                )
                PrivacyLevel.PARANOID -> prefs.copy(
                    privacyLevel = PrivacyLevel.PARANOID,
                    shieldEnabledGlobally = true,
                    cosmeticBlockingEnabled = true,
                    stripTrackingParamsEnabled = true,
                    blockPopupsAndRedirects = true,
                    blockAds = true,
                    blockTrackers = true,
                    blockSocial = true,
                    blockAnnoyances = true,
                    httpsOnlyMode = true,
                    blockThirdPartyCookies = true,
                    sendDoNotTrack = true,
                    sendGlobalPrivacyControl = true,
                    enableWebRtcProtection = true,
                    enableAntiFingerprinting = true,
                    safeBrowsingWarningsEnabled = true,
                    mixedContentPolicy = MixedContentPolicy.NEVER_ALLOW,
                    secureDnsProvider = if (com.fevro.browser.data.RegionDetector.isChinaMainland) {
                        SecureDnsProvider.SYSTEM
                    } else {
                        SecureDnsProvider.QUAD9
                    },
                    clearCacheOnExit = true,
                    allowGeolocationGlobally = false
                )
            }
        }
        analyticsTracker.recordFeatureUsed(
            "privacy_level_${level.name.lowercase()}",
            isIncognito = _uiState.value.activeTab?.isIncognito == true
        )
        showMessage("Privacy level set to ${level.label}")
    }

    fun onPipModeChanged(inPip: Boolean) {
        val activeId = _uiState.value.activeTabId
        if (activeId.isNotBlank()) {
            sessionManager.setPipModeForTab(
                tabId = activeId,
                inPip = inPip,
                isNativeFullscreen = _fullscreenCustomView.value != null
            )
        }
    }

    fun assignTabToGroup(tabId: String, groupId: String?) {
        val groupName = groupId?.let { id -> _uiState.value.tabGroups.firstOrNull { it.id == id }?.name }
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { if (it.id == tabId) it.copy(groupId = groupId) else it },
                snackbarMessage = if (groupName != null) "Added tab to \"$groupName\"" else "Removed tab from category",
                canUndoClosedTabs = false
            )
        }
    }

    fun ungroupCategory(groupId: String) {
        val groupName = _uiState.value.tabGroups.firstOrNull { it.id == groupId }?.name ?: "category"
        _uiState.update { state ->
            state.copy(
                tabGroups = state.tabGroups.filterNot { it.id == groupId },
                tabs = state.tabs.map { if (it.groupId == groupId) it.copy(groupId = null) else it },
                activeTabGroupFilterId = if (state.activeTabGroupFilterId == groupId) null else state.activeTabGroupFilterId,
                snackbarMessage = "Ungrouped \"$groupName\" (tabs kept open)",
                canUndoClosedTabs = false
            )
        }
    }

    fun renameAndRecolorGroup(groupId: String, newName: String, newColor: TabGroupColor) {
        _uiState.update { state ->
            state.copy(
                tabGroups = state.tabGroups.map {
                    if (it.id == groupId) it.copy(name = newName.trim().ifBlank { it.name }, color = newColor) else it
                }
            )
        }
    }

    fun toggleGroupCollapsed(groupId: String) {
        _uiState.update { state ->
            state.copy(
                tabGroups = state.tabGroups.map {
                    if (it.id == groupId) it.copy(isCollapsed = !it.isCollapsed) else it
                }
            )
        }
    }

    fun closeTabGroup(groupId: String) {
        val ids = _uiState.value.tabs.filter { it.groupId == groupId }.map { it.id }.toSet()
        if (ids.isEmpty()) {
            ungroupCategory(groupId)
        } else {
            closeTabs(ids)
        }
    }

    // --- Multi-Select Bulk Tab Operations ---

    fun setTabMultiSelectMode(enabled: Boolean, initialTabId: String? = null) {
        _uiState.update {
            it.copy(
                isTabMultiSelectMode = enabled,
                selectedTabIds = if (enabled && initialTabId != null) setOf(initialTabId) else emptySet()
            )
        }
    }

    fun toggleTabSelected(tabId: String) {
        _uiState.update { state ->
            val next = state.selectedTabIds.toMutableSet()
            if (!next.add(tabId)) next.remove(tabId)
            state.copy(
                isTabMultiSelectMode = next.isNotEmpty() || state.isTabMultiSelectMode,
                selectedTabIds = next
            )
        }
    }

    fun selectAllTabsInCurrentSegment() {
        val state = _uiState.value
        val segmentIds = state.tabs.filter { it.isIncognito == state.tabSwitcherIncognitoSegment }.map { it.id }.toSet()
        val allSelected = segmentIds.isNotEmpty() && state.selectedTabIds.containsAll(segmentIds)
        _uiState.update {
            it.copy(
                isTabMultiSelectMode = true,
                selectedTabIds = if (allSelected) emptySet() else segmentIds
            )
        }
    }

    fun closeSelectedTabs() {
        closeTabs(_uiState.value.selectedTabIds)
    }

    fun closeOtherTabsInSegment() {
        val state = _uiState.value
        val keepId = state.activeTabId
        val toClose = state.tabs
            .filter { it.isIncognito == state.tabSwitcherIncognitoSegment && it.id != keepId && !it.isPinned }
            .map { it.id }
            .toSet()
        if (toClose.isEmpty()) {
            showMessage("No unpinned tabs to close")
            return
        }
        closeTabs(toClose)
    }

    fun closeAllTabsInSegment() {
        val state = _uiState.value
        val toClose = state.tabs
            .filter { it.isIncognito == state.tabSwitcherIncognitoSegment && !it.isPinned }
            .map { it.id }
            .toSet()
        if (toClose.isEmpty()) {
            showMessage("Pinned tabs are protected from Close All")
            return
        }
        closeTabs(toClose)
    }

    fun togglePinTab(tabId: String) {
        val target = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val nextPinned = !target.isPinned
        updateTab(tabId) { it.copy(isPinned = nextPinned, isArchived = if (nextPinned) false else it.isArchived) }
        showMessage(if (nextPinned) "Tab pinned & protected" else "Tab unpinned")
    }

    fun duplicateTab(tabId: String) {
        val target = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val created = createNewTab(
            url = target.url,
            isIncognito = target.isIncognito,
            groupId = target.groupId,
            switchToTab = true
        )
        if (target.isDesktopMode != created.isDesktopMode || target.textZoomPercent != created.textZoomPercent) {
            updateTab(created.id) {
                it.copy(
                    isDesktopMode = target.isDesktopMode,
                    textZoomPercent = target.textZoomPercent
                )
            }
        }
        showMessage("Tab duplicated")
    }

    fun setAutoRefreshForActiveTab(intervalSec: Int) {
        val tab = _uiState.value.activeTab ?: return
        val clamped = intervalSec.coerceIn(0, 600)
        cancelAutoRefreshForTab(tab.id)
        updateTab(tab.id) { it.copy(autoRefreshIntervalSec = clamped) }
        if (clamped <= 0 || tab.isStartPage) {
            if (clamped == 0) showMessage("Auto-refresh turned off")
            return
        }
        autoRefreshJobsByTab[tab.id] = viewModelScope.launch {
            while (true) {
                delay(clamped * 1000L)
                val current = _uiState.value.tabs.firstOrNull { it.id == tab.id } ?: break
                if (current.isStartPage || current.autoRefreshIntervalSec != clamped) break
                if (!current.isLoading && !current.hasError) {
                    sessionManager.reload(current.id)
                }
            }
        }
        val label = if (clamped >= 60) "${clamped / 60}m" else "${clamped}s"
        showMessage("Auto-refresh every $label")
    }

    private fun cancelAutoRefreshForTab(tabId: String) {
        autoRefreshJobsByTab.remove(tabId)?.cancel()
    }

    fun toggleEyeCareFilter() {
        val next = !_uiState.value.preferences.eyeCareFilterEnabled
        updatePreferences { it.copy(eyeCareFilterEnabled = next) }
        showMessage(if (next) "Eye-Care Night Warmth enabled" else "Eye-Care Night Warmth off")
    }

    // --- Page Features: Desktop Mode, Zoom, Find-in-Page, Reader View, View Source, Print ---

    fun toggleDesktopModeForActiveTab() {
        val tab = _uiState.value.activeTab ?: return
        val next = !tab.isDesktopMode
        val rewrittenUrl = sessionManager.setDesktopMode(tab.id, next)
        updateTab(tab.id) {
            it.copy(
                isDesktopMode = next,
                url = rewrittenUrl ?: it.url,
                isLoading = if (rewrittenUrl != null) true else it.isLoading
            )
        }
        showMessage(if (next) "Desktop site enabled" else "Mobile site enabled")
    }

    fun setZoomForActiveTab(zoomPercent: Int) {
        val tab = _uiState.value.activeTab ?: return
        val clamped = zoomPercent.coerceIn(50, 200)
        updateTab(tab.id) { it.copy(textZoomPercent = clamped) }
        sessionManager.setTextZoom(tab.id, clamped)
    }

    fun openFindInPage() {
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                findInPage = FindInPageState(isActive = true),
                isChromeVisible = true
            )
        }
    }

    fun updateFindInPageQuery(query: String) {
        val tab = _uiState.value.activeTab ?: return
        _uiState.update { it.copy(findInPage = it.findInPage.copy(query = query)) }
        sessionManager.findInPage(tab.id, query)
    }

    fun findNextMatch(forward: Boolean) {
        val tab = _uiState.value.activeTab ?: return
        sessionManager.findNext(tab.id, forward)
    }

    fun closeFindInPage() {
        _uiState.value.activeTab?.let { sessionManager.clearFindMatches(it.id) }
        _uiState.update { it.copy(findInPage = FindInPageState()) }
    }

    fun openReaderView() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) {
            showMessage("Open an article page to use Reading Mode")
            return
        }
        analyticsTracker.recordFeatureUsed("reader_view", isIncognito = tab.isIncognito)
        readerTtsController.stopAndHide()
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                activeOverlay = ActiveOverlay.READER_VIEW,
                isExtractingReader = true,
                activeReaderFromOffline = false,
                readerArticle = null
            )
        }
        sessionManager.extractReaderArticle(tab.id) { jsonStr ->
            val article = parseReaderJson(jsonStr, tab.url, tab.title)
            readerTtsController.prepareArticle(article)
            _uiState.update {
                it.copy(
                    isExtractingReader = false,
                    readerArticle = article
                )
            }
        }
    }

    // --- Offline Reading List ---

    fun openReadingList() {
        analyticsTracker.recordFeatureUsed("reading_list", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        readerTtsController.stopAndHide()
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.READING_LIST,
                activeSheet = ActiveBottomSheet.NONE,
                isChromeVisible = true
            )
        }
    }

    fun saveActivePageToReadingList() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || !tab.url.startsWith("http")) {
            showMessage("Open a webpage to save it offline")
            return
        }
        analyticsTracker.recordFeatureUsed("reading_list_save", isIncognito = tab.isIncognito)
        _uiState.update { it.copy(activeSheet = ActiveBottomSheet.NONE) }
        sessionManager.extractReaderArticle(tab.id) { jsonStr ->
            val parsed = parseReaderJson(jsonStr, tab.url, tab.title)
            val fallbackArticle = parsed ?: ReaderArticle(
                title = tab.title.ifBlank { tab.displayHost },
                byline = "",
                siteName = tab.displayHost,
                url = tab.url,
                wordCount = 0,
                blocks = listOf(
                    ReaderBlock(
                        kind = "paragraph",
                        text = "Saved link snapshot for ${tab.title.ifBlank { tab.displayHost }} (${tab.url}). Open live page when online to view full dynamic media."
                    )
                )
            )
            persistArticleToReadingList(fallbackArticle)
        }
    }

    fun saveCurrentReaderArticleToReadingList() {
        val article = _uiState.value.readerArticle ?: return
        val isIncognito = _uiState.value.activeTab?.isIncognito == true
        analyticsTracker.recordFeatureUsed("reading_list_save", isIncognito = isIncognito)
        persistArticleToReadingList(article)
    }

    private fun persistArticleToReadingList(article: ReaderArticle) {
        viewModelScope.launch(Dispatchers.IO) {
            val blocksArray = JSONArray()
            article.blocks.forEach { block ->
                blocksArray.put(
                    JSONObject().apply {
                        put("kind", block.kind)
                        put("text", block.text)
                    }
                )
            }
            val excerpt = article.blocks
                .firstOrNull { it.kind == "paragraph" && it.text.length >= 24 }
                ?.text
                ?.take(180)
                ?: article.blocks.firstOrNull()?.text?.take(180).orEmpty()

            val entity = ReadingListEntity(
                url = article.url,
                title = article.title.ifBlank { SwiftShieldEngine.normalizeHost(article.url) },
                siteName = article.siteName.ifBlank { SwiftShieldEngine.normalizeHost(article.url) },
                byline = article.byline,
                publishedDate = article.publishedDate,
                leadImageUrl = article.leadImageUrl,
                excerpt = excerpt,
                wordCount = article.wordCount,
                readingMinutes = article.readingMinutes,
                blocksJson = blocksArray.toString(),
                isRead = false
            )
            repository.saveReadingListItem(entity)
            showMessage("Saved \"${entity.title.take(36)}\" for offline reading")
        }
    }

    fun openOfflineReadingListItem(item: ReadingListEntity) {
        analyticsTracker.recordFeatureUsed("reading_list_open_offline", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        val blocks = runCatching {
            val arr = JSONArray(item.blocksJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val text = obj.optString("text", "").trim()
                    if (text.isNotEmpty()) {
                        add(ReaderBlock(kind = obj.optString("kind", "paragraph"), text = text))
                    }
                }
            }
        }.getOrDefault(emptyList())

        val article = ReaderArticle(
            title = item.title,
            byline = item.byline,
            siteName = item.siteName.ifBlank { SwiftShieldEngine.normalizeHost(item.url) },
            url = item.url,
            wordCount = item.wordCount,
            blocks = blocks.ifEmpty {
                listOf(ReaderBlock("paragraph", item.excerpt.ifBlank { item.url }))
            },
            publishedDate = item.publishedDate,
            leadImageUrl = item.leadImageUrl
        )
        readerTtsController.stopAndHide()
        readerTtsController.prepareArticle(article)
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.READER_VIEW,
                activeSheet = ActiveBottomSheet.NONE,
                isExtractingReader = false,
                activeReaderFromOffline = true,
                readerArticle = article
            )
        }
        if (!item.isRead) {
            viewModelScope.launch(Dispatchers.IO) {
                repository.setReadingListRead(item.id, true)
            }
        }
    }

    fun toggleReadingListRead(item: ReadingListEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.setReadingListRead(item.id, !item.isRead)
        }
    }

    fun deleteReadingListItem(item: ReadingListEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteReadingListItem(item.id)
            showMessage("Removed from Reading List")
        }
    }

    fun clearReadReadingListItems() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearReadReadingListItems()
            showMessage("Cleared read articles")
        }
    }

    // --- Reader Mode Text-to-Speech ---

    fun toggleReaderTtsBar() {
        val isIncognito = _uiState.value.activeTab?.isIncognito == true
        analyticsTracker.recordFeatureUsed("reader_tts", isIncognito = isIncognito)
        readerTtsController.toggleBarVisibility(_uiState.value.readerArticle)
    }

    fun ttsTogglePlayPause() {
        readerTtsController.togglePlayPause(_uiState.value.readerArticle)
    }

    fun ttsSkipNext() {
        readerTtsController.skipNext()
    }

    fun ttsSkipPrevious() {
        readerTtsController.skipPrevious()
    }

    fun ttsCycleSpeed() {
        readerTtsController.cycleSpeechRate()
    }

    fun ttsStop() {
        readerTtsController.stopAndHide()
    }

    // --- Per-Site Permissions Panel ---

    fun openSitePermissionsSheet() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) {
            showMessage("Open a website to manage per-site permissions")
            return
        }
        analyticsTracker.recordFeatureUsed("site_permissions", isIncognito = tab.isIncognito)
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.SITE_PERMISSIONS,
                isChromeVisible = true
            )
        }
    }

    fun updateSitePermissionForActiveHost(
        transform: (SitePermissionEntity) -> SitePermissionEntity,
        reloadAfter: Boolean = false
    ) {
        val tab = _uiState.value.activeTab ?: return
        val host = SwiftShieldEngine.normalizeHost(tab.url)
        if (host.isBlank()) return
        val current = _uiState.value.sitePermissionsByHost[host] ?: SitePermissionEntity(host = host)
        val updated = transform(current).copy(host = host)
        val defaultZoom = _uiState.value.preferences.defaultTextZoomPercent
        val defaultDesktop = _uiState.value.preferences.defaultDesktopMode

        // Immediately sync per-site zoom and desktop overrides to the active WebView & TabSession
        if (updated.textZoomPercent != current.textZoomPercent) {
            val effectiveZoom = if (updated.textZoomPercent in 50..200) updated.textZoomPercent else defaultZoom
            updateTab(tab.id) { it.copy(textZoomPercent = effectiveZoom) }
            sessionManager.setTextZoom(tab.id, effectiveZoom)
        }
        if (updated.desktopMode != current.desktopMode) {
            val effectiveDesktop = when (updated.desktopModePolicy) {
                SitePermissionPolicy.ALLOW -> true
                SitePermissionPolicy.BLOCK -> false
                SitePermissionPolicy.DEFAULT, SitePermissionPolicy.ASK -> defaultDesktop
            }
            val rewrittenUrl = sessionManager.setDesktopMode(tab.id, effectiveDesktop)
            updateTab(tab.id) {
                it.copy(
                    isDesktopMode = effectiveDesktop,
                    url = rewrittenUrl ?: it.url,
                    isLoading = if (rewrittenUrl != null) true else it.isLoading
                )
            }
        }

        viewModelScope.launch(Dispatchers.IO) {
            repository.upsertSitePermission(updated)
        }
        if (reloadAfter) {
            viewModelScope.launch {
                delay(120)
                sessionManager.reload(tab.id)
            }
        }
    }

    fun resetSitePermissionsForActiveHost() {
        val tab = _uiState.value.activeTab ?: return
        val host = SwiftShieldEngine.normalizeHost(tab.url)
        if (host.isBlank()) return
        val prefs = _uiState.value.preferences
        updateTab(tab.id) {
            it.copy(
                textZoomPercent = prefs.defaultTextZoomPercent,
                isDesktopMode = prefs.defaultDesktopMode
            )
        }
        sessionManager.setTextZoom(tab.id, prefs.defaultTextZoomPercent)
        sessionManager.setDesktopMode(tab.id, prefs.defaultDesktopMode)
        viewModelScope.launch(Dispatchers.IO) {
            repository.resetSitePermission(host)
        }
        showMessage("Site settings reset for $host")
        viewModelScope.launch {
            delay(120)
            sessionManager.reload(tab.id)
        }
    }

    fun resolvePendingSitePermission(allow: Boolean, rememberChoice: Boolean) {
        val prompt = _uiState.value.pendingSitePermissionPrompt ?: return
        _uiState.update { it.copy(pendingSitePermissionPrompt = null) }
        sessionManager.resolvePendingSitePermission(prompt.id, allow)
        if (rememberChoice && prompt.host.isNotBlank()) {
            val policy = if (allow) SitePermissionPolicy.ALLOW.name else SitePermissionPolicy.BLOCK.name
            val existing = _uiState.value.sitePermissionsByHost[prompt.host] ?: SitePermissionEntity(host = prompt.host)
            var next = existing
            prompt.requestedKinds.forEach { kind ->
                next = when (kind) {
                    SitePermissionKind.CAMERA -> next.copy(camera = policy)
                    SitePermissionKind.MICROPHONE -> next.copy(microphone = policy)
                    SitePermissionKind.LOCATION -> next.copy(location = policy)
                }
            }
            viewModelScope.launch(Dispatchers.IO) {
                repository.upsertSitePermission(next)
            }
        }
    }

    // --- Safe Browsing Threat Warning Controls ---

    fun safeBrowsingBackToSafety() {
        val tab = _uiState.value.activeTab ?: return
        sessionManager.resolveSafeBrowsingWarning(tab.id, proceedAnyway = false, targetUrl = tab.safeBrowsingUrl)
        if (sessionManager.goBack(tab.id)) {
            updateTab(tab.id) {
                it.copy(
                    hasError = false,
                    isSecurityBlocked = false,
                    isSafeBrowsingWarning = false,
                    safeBrowsingThreatBadge = "",
                    safeBrowsingUrl = ""
                )
            }
        } else {
            goHome()
        }
    }

    fun safeBrowsingProceedAnyway() {
        val tab = _uiState.value.activeTab ?: return
        val target = tab.safeBrowsingUrl.ifBlank { tab.url }
        updateTab(tab.id) {
            it.copy(
                hasError = false,
                isSecurityBlocked = false,
                isSafeBrowsingWarning = false,
                safeBrowsingThreatBadge = "",
                isLoading = true,
                progress = 15
            )
        }
        sessionManager.resolveSafeBrowsingWarning(tab.id, proceedAnyway = true, targetUrl = target)
    }

    // --- Long-Press Home Screen Launcher Shortcuts ---

    fun handleLauncherShortcut(action: String) {
        analyticsTracker.recordFeatureUsed(
            "launcher_shortcut",
            isIncognito = action == MainActivity.ACTION_SHORTCUT_INCOGNITO
        )
        when (action) {
            MainActivity.ACTION_SHORTCUT_NEW_TAB -> {
                createNewTab(url = "", isIncognito = false, switchToTab = true)
            }
            MainActivity.ACTION_SHORTCUT_INCOGNITO -> {
                createNewTab(url = "", isIncognito = true, switchToTab = true)
            }
            MainActivity.ACTION_SHORTCUT_READING_LIST -> {
                openReadingList()
            }
        }
    }

    fun handleWidgetAction(action: String) {
        analyticsTracker.recordFeatureUsed("home_widget", isIncognito = false)
        when (action) {
            MainActivity.ACTION_WIDGET_SEARCH -> {
                val active = _uiState.value.activeTab
                if (active == null || active.isIncognito) {
                    createNewTab(url = "", isIncognito = false, switchToTab = true)
                }
                openOmnibox()
            }
            MainActivity.ACTION_WIDGET_VOICE_SEARCH -> {
                val active = _uiState.value.activeTab
                if (active == null || active.isIncognito) {
                    createNewTab(url = "", isIncognito = false, switchToTab = true)
                }
                _uiState.update { it.copy(pendingVoiceSearchNonce = System.nanoTime()) }
            }
            MainActivity.ACTION_WIDGET_QR_SCANNER -> {
                _uiState.update { it.copy(activeOverlay = ActiveOverlay.QR_SCANNER, activeSheet = ActiveBottomSheet.NONE) }
            }
            MainActivity.ACTION_WIDGET_BOOKMARKS -> {
                openLibrary(LibraryTab.BOOKMARKS)
            }
        }
    }

    fun openViewSource() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                activeOverlay = ActiveOverlay.VIEW_SOURCE,
                isExtractingSource = true,
                pageSourceCode = ""
            )
        }
        sessionManager.extractPageSource(tab.id) { html ->
            _uiState.update { it.copy(isExtractingSource = false, pageSourceCode = html) }
        }
    }

    fun openDevTools() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) {
            showMessage("Open a webpage to use Developer Tools")
            return
        }
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                activeOverlay = ActiveOverlay.DEV_TOOLS,
                isLoadingDevDiagnostics = true,
                devPageDiagnostics = null
            )
        }
        refreshDevPageDiagnostics()
    }

    fun refreshDevPageDiagnostics() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        _uiState.update { it.copy(isLoadingDevDiagnostics = true) }
        sessionManager.extractDevPageDiagnostics(tab.id) { diag ->
            _uiState.update { it.copy(isLoadingDevDiagnostics = false, devPageDiagnostics = diag) }
        }
    }

    fun evaluateDevToolsJs(code: String) {
        val tab = _uiState.value.activeTab ?: return
        val trimmed = code.trim()
        if (trimmed.isEmpty() || tab.isStartPage) return
        appendDevConsoleEntry(
            tabId = tab.id,
            entry = DevConsoleEntry(
                level = DevConsoleLevel.INFO,
                message = "> $trimmed",
                source = "repl"
            )
        )
        sessionManager.evaluateDevToolsJs(tab.id, trimmed) { result ->
            val level = if (result.startsWith("Error:")) DevConsoleLevel.ERROR else DevConsoleLevel.RESULT
            appendDevConsoleEntry(
                tabId = tab.id,
                entry = DevConsoleEntry(
                    level = level,
                    message = result,
                    source = "repl"
                )
            )
        }
    }

    fun clearDevConsoleForActiveTab() {
        val tabId = _uiState.value.activeTabId
        _uiState.update { state ->
            state.copy(devConsoleEntriesByTab = state.devConsoleEntriesByTab - tabId)
        }
    }

    fun clearDevNetworkForActiveTab() {
        val tabId = _uiState.value.activeTabId
        synchronized(pendingNetworkLogsByTab) { pendingNetworkLogsByTab.remove(tabId) }
        _uiState.update { state ->
            state.copy(devNetworkEntriesByTab = state.devNetworkEntriesByTab - tabId)
        }
    }

    fun blockNetworkHostFromDevTools(host: String) {
        val clean = SwiftShieldEngine.normalizeHost(host)
        if (clean.isBlank()) return
        addCustomBlockedDomain(clean)
        showMessage("Blocked $clean")
    }

    fun setDevLocalStorageItem(key: String, value: String) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        sessionManager.setLocalStorageItem(tab.id, key, value) {
            refreshDevPageDiagnostics()
            showMessage("Saved $key")
        }
    }

    fun removeDevStorageItem(area: String, key: String) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        sessionManager.removeStorageItem(tab.id, area, key) {
            refreshDevPageDiagnostics()
            showMessage("Removed $key")
        }
    }

    fun clearDevOriginWebStorage() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        sessionManager.clearOriginWebStorage(tab.id) {
            refreshDevPageDiagnostics()
            showMessage("Cleared site storage")
        }
    }

    // ─── Wave 4: Command Palette ───────────────────────────────────────────────

    fun openCommandPalette() {
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                activeOverlay = ActiveOverlay.COMMAND_PALETTE
            )
        }
    }

    fun executeCommandPaletteItem(
        item: com.fevro.browser.engine.CommandPaletteItem,
        activityContext: Context,
        onCopyText: (String) -> Unit
    ) {
        _uiState.update { it.copy(activeOverlay = ActiveOverlay.NONE) }
        item.mathAnswer?.let { answer ->
            onCopyText(answer)
            showMessage("Copied $answer")
            return
        }
        item.tabId?.let { targetTabId ->
            selectTab(targetTabId)
            return
        }
        item.noteHost?.let { host ->
            openSiteNotes(host)
            return
        }
        item.url?.let { targetUrl ->
            navigateActiveTab(targetUrl)
            return
        }
        when (item.actionId) {
            com.fevro.browser.engine.CommandActionId.NEW_TAB -> createNewTab(isIncognito = false)
            com.fevro.browser.engine.CommandActionId.NEW_INCOGNITO -> createNewTab(isIncognito = true)
            com.fevro.browser.engine.CommandActionId.TOGGLE_SPLIT_SCREEN -> toggleSplitScreen()
            com.fevro.browser.engine.CommandActionId.READER_MODE -> openReaderView()
            com.fevro.browser.engine.CommandActionId.ELEMENT_ZAPPER -> startElementZapperForActiveTab()
            com.fevro.browser.engine.CommandActionId.PAGE_MEDIA -> openPageMediaExtractor()
            com.fevro.browser.engine.CommandActionId.SITE_NOTES -> openSiteNotes()
            com.fevro.browser.engine.CommandActionId.CLIP_PAGE_SELECTION -> clipActivePageSelectionToNotes()
            com.fevro.browser.engine.CommandActionId.DEV_TOOLS -> openDevTools()
            com.fevro.browser.engine.CommandActionId.SAVE_ARCHIVE -> saveActivePageWebArchive()
            com.fevro.browser.engine.CommandActionId.FIND_IN_PAGE -> openFindInPage()
            com.fevro.browser.engine.CommandActionId.TOGGLE_EYE_CARE -> toggleEyeCareFilter()
            com.fevro.browser.engine.CommandActionId.TOGGLE_DESKTOP -> toggleDesktopModeForActiveTab()
            com.fevro.browser.engine.CommandActionId.TOGGLE_MUTE -> _uiState.value.activeTab?.let { toggleMuteTab(it.id) }
            com.fevro.browser.engine.CommandActionId.QR_SHARE -> openQrShareForActiveTab()
            com.fevro.browser.engine.CommandActionId.PAGE_SNAPSHOT -> captureAndShareActivePageSnapshot(activityContext)
            com.fevro.browser.engine.CommandActionId.USER_SCRIPTS -> openUserScripts()
            com.fevro.browser.engine.CommandActionId.READING_LIST -> openReadingList()
            com.fevro.browser.engine.CommandActionId.DOWNLOADS -> openDownloads()
            com.fevro.browser.engine.CommandActionId.PASSWORDS -> openPasswordVault()
            com.fevro.browser.engine.CommandActionId.SETTINGS -> openSettings(SettingsSection.GENERAL)
            com.fevro.browser.engine.CommandActionId.BURN_SESSION -> burnSessionData()
            com.fevro.browser.engine.CommandActionId.AUTO_SCROLL -> toggleAutoScroll()
            com.fevro.browser.engine.CommandActionId.HIBERNATE_IDLE_TABS -> hibernateBackgroundTabsNow()
            null -> Unit
        }
    }

    // ─── Wave 5: Workspaces, Smart Tab Sleep, Incognito Lock & Auto-Scroll ────

    fun selectWorkspace(workspaceId: String, stayInTabSwitcher: Boolean = false) {
        val state = _uiState.value
        val targetWorkspace = state.workspaces.firstOrNull { it.id == workspaceId } ?: return
        val previousWorkspaceId = state.activeWorkspaceId
        val previousWorkspace = state.workspaces.firstOrNull { it.id == previousWorkspaceId }

        // Auto-suspend tabs in the workspace we're leaving if configured by the user
        if (previousWorkspace != null && previousWorkspace.id != workspaceId && previousWorkspace.autoSuspendOnSwitch) {
            val autoProtected = buildSet {
                state.activeMediaTabId?.let { add(it) }
            }
            val toSuspend = com.fevro.browser.engine.TabMemorySaver.findWorkspaceTabsToSleep(
                tabs = state.tabs,
                workspaceId = previousWorkspace.id,
                isIncognito = false,
                protectedTabIds = autoProtected
            )
            if (toSuspend.isNotEmpty()) {
                val sleptIds = toSuspend.map { it.id }.toSet()
                toSuspend.forEach { sessionManager.hibernateTab(it.id) }
                _uiState.update { cur ->
                    cur.copy(
                        tabs = cur.tabs.map { if (it.id in sleptIds) it.copy(isSleeping = true, isLoading = false) else it },
                        activeWebViewPoolCount = sessionManager.activePoolCount()
                    )
                }
            }
        }

        if (stayInTabSwitcher) {
            _uiState.update {
                it.copy(
                    activeWorkspaceId = workspaceId,
                    tabSwitcherIncognitoSegment = false,
                    activeTabGroupFilterId = null,
                    isTabMultiSelectMode = false,
                    selectedTabIds = emptySet()
                )
            }
            return
        }
        if (_uiState.value.splitScreen.isActive) exitSplitScreen()
        val latest = _uiState.value
        val existingInWorkspace = latest.tabs
            .filter { !it.isIncognito && !it.isArchived && it.workspaceId == workspaceId }
            .sortedByDescending { it.lastActiveAt }
        if (existingInWorkspace.isNotEmpty()) {
            val target = existingInWorkspace.first()
            _uiState.update {
                it.copy(
                    activeWorkspaceId = workspaceId,
                    tabSwitcherIncognitoSegment = false,
                    activeTabGroupFilterId = null
                )
            }
            selectTab(target.id)
        } else {
            _uiState.update {
                it.copy(
                    activeWorkspaceId = workspaceId,
                    tabSwitcherIncognitoSegment = false,
                    activeTabGroupFilterId = null
                )
            }
            createNewTab(
                url = targetWorkspace.defaultHomeUrl,
                isIncognito = false,
                switchToTab = true
            )
        }
    }

    fun createWorkspace(
        name: String,
        color: TabGroupColor,
        icon: com.fevro.browser.data.WorkspaceIcon = com.fevro.browser.data.WorkspaceIcon.PERSONAL,
        autoSuspendOnSwitch: Boolean = false,
        defaultHomeUrl: String = "",
        stayInTabSwitcher: Boolean = false
    ) {
        val (nextList, created) = com.fevro.browser.data.WorkspaceStore.createWorkspace(
            existing = _uiState.value.workspaces,
            name = name,
            color = color,
            icon = icon,
            autoSuspendOnSwitch = autoSuspendOnSwitch,
            defaultHomeUrl = defaultHomeUrl
        )
        if (created == null) return
        _uiState.update { it.copy(workspaces = nextList) }
        viewModelScope.launch(Dispatchers.IO) { workspaceStore.saveWorkspaces(nextList) }
        selectWorkspace(created.id, stayInTabSwitcher = stayInTabSwitcher)
        showMessage("Workspace \"${created.name}\" created")
    }

    fun updateWorkspace(
        workspaceId: String,
        name: String,
        color: TabGroupColor,
        icon: com.fevro.browser.data.WorkspaceIcon,
        autoSuspendOnSwitch: Boolean? = null,
        defaultHomeUrl: String? = null
    ) {
        val nextList = com.fevro.browser.data.WorkspaceStore.updateWorkspace(
            existing = _uiState.value.workspaces,
            id = workspaceId,
            name = name,
            color = color,
            icon = icon,
            autoSuspendOnSwitch = autoSuspendOnSwitch,
            defaultHomeUrl = defaultHomeUrl
        )
        val updated = nextList.firstOrNull { it.id == workspaceId } ?: return
        _uiState.update { it.copy(workspaces = nextList) }
        viewModelScope.launch(Dispatchers.IO) { workspaceStore.saveWorkspaces(nextList) }
        showMessage("Updated workspace \"${updated.name}\"")
    }

    fun suspendInactiveWorkspaces() {
        val state = _uiState.value
        val candidates = com.fevro.browser.engine.TabMemorySaver.findOtherWorkspaceTabsToSleep(
            tabs = state.tabs,
            activeWorkspaceId = state.activeWorkspaceId,
            protectedTabIds = protectedMemoryTabIds(state)
        )
        if (candidates.isEmpty()) {
            showMessage("All background workspace tabs are already suspended")
            return
        }
        val sleptIds = candidates.map { it.id }.toSet()
        candidates.forEach { sessionManager.hibernateTab(it.id) }
        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map { if (it.id in sleptIds) it.copy(isSleeping = true, isLoading = false) else it },
                activeWebViewPoolCount = sessionManager.activePoolCount()
            )
        }
        val savedMb = com.fevro.browser.engine.TabMemorySaver.estimateSavedMemoryMb(sleptIds.size)
        showMessage("Suspended ${sleptIds.size} tabs in other spaces (~${savedMb} MB freed)")
    }

    fun deleteWorkspace(workspaceId: String) {
        if (workspaceId == com.fevro.browser.data.BrowserWorkspace.DEFAULT_ID) return
        val deletedName = _uiState.value.workspaces.firstOrNull { it.id == workspaceId }?.name
        val nextList = com.fevro.browser.data.WorkspaceStore.deleteWorkspace(_uiState.value.workspaces, workspaceId)
        _uiState.update { state ->
            val wasActiveWorkspace = state.activeWorkspaceId == workspaceId
            state.copy(
                workspaces = nextList,
                activeWorkspaceId = if (wasActiveWorkspace) {
                    com.fevro.browser.data.BrowserWorkspace.DEFAULT_ID
                } else state.activeWorkspaceId,
                activeTabGroupFilterId = if (wasActiveWorkspace) null else state.activeTabGroupFilterId,
                tabGroups = state.tabGroups.map { group ->
                    if (group.workspaceId == workspaceId) {
                        group.copy(workspaceId = com.fevro.browser.data.BrowserWorkspace.DEFAULT_ID)
                    } else group
                },
                tabs = state.tabs.map { tab ->
                    if (tab.workspaceId == workspaceId) {
                        tab.copy(workspaceId = com.fevro.browser.data.BrowserWorkspace.DEFAULT_ID)
                    } else tab
                }
            )
        }
        viewModelScope.launch(Dispatchers.IO) { workspaceStore.saveWorkspaces(nextList) }
        showMessage(if (deletedName != null) "Moved tabs to Personal and deleted \"$deletedName\"" else "Workspace removed")
    }

    fun moveTabToWorkspace(tabId: String, targetWorkspaceId: String) {
        val state = _uiState.value
        val workspace = state.workspaces.firstOrNull { it.id == targetWorkspaceId } ?: return
        val tab = state.tabs.firstOrNull { it.id == tabId } ?: return
        if (tab.isIncognito || tab.workspaceId == targetWorkspaceId) return
        val tabGroupWs = tab.groupId?.let { gid -> state.tabGroups.firstOrNull { it.id == gid }?.workspaceId }
        val clearGroup = tabGroupWs != null && tabGroupWs != targetWorkspaceId
        _uiState.update { cur ->
            cur.copy(
                tabs = cur.tabs.map { t ->
                    if (t.id == tabId) {
                        t.copy(
                            workspaceId = targetWorkspaceId,
                            groupId = if (clearGroup) null else t.groupId
                        )
                    } else t
                },
                snackbarMessage = "Moved tab to \"${workspace.name}\"",
                canUndoClosedTabs = false
            )
        }
    }

    fun moveTabsToWorkspace(tabIds: Set<String>, targetWorkspaceId: String) {
        val state = _uiState.value
        val workspace = state.workspaces.firstOrNull { it.id == targetWorkspaceId } ?: return
        val movableIds = state.tabs
            .filter { it.id in tabIds && !it.isIncognito && it.workspaceId != targetWorkspaceId }
            .map { it.id }
            .toSet()
        if (movableIds.isEmpty()) {
            _uiState.update { it.copy(isTabMultiSelectMode = false, selectedTabIds = emptySet()) }
            return
        }
        val groupWsById = state.tabGroups.associate { it.id to it.workspaceId }
        _uiState.update { cur ->
            cur.copy(
                tabs = cur.tabs.map { t ->
                    if (t.id in movableIds) {
                        val clearGroup = t.groupId != null && groupWsById[t.groupId] != targetWorkspaceId
                        t.copy(
                            workspaceId = targetWorkspaceId,
                            groupId = if (clearGroup) null else t.groupId
                        )
                    } else t
                },
                isTabMultiSelectMode = false,
                selectedTabIds = emptySet(),
                snackbarMessage = "Moved ${movableIds.size} ${if (movableIds.size == 1) "tab" else "tabs"} to \"${workspace.name}\"",
                canUndoClosedTabs = false
            )
        }
    }

    fun moveGroupToWorkspace(groupId: String, targetWorkspaceId: String) {
        val state = _uiState.value
        val workspace = state.workspaces.firstOrNull { it.id == targetWorkspaceId } ?: return
        val group = state.tabGroups.firstOrNull { it.id == groupId } ?: return
        if (group.isIncognito || group.workspaceId == targetWorkspaceId) return
        _uiState.update { cur ->
            cur.copy(
                tabGroups = cur.tabGroups.map { g ->
                    if (g.id == groupId) g.copy(workspaceId = targetWorkspaceId) else g
                },
                tabs = cur.tabs.map { t ->
                    if (t.groupId == groupId && !t.isIncognito) t.copy(workspaceId = targetWorkspaceId) else t
                },
                activeTabGroupFilterId = if (cur.activeTabGroupFilterId == groupId) null else cur.activeTabGroupFilterId,
                snackbarMessage = "Moved \"${group.name}\" to \"${workspace.name}\"",
                canUndoClosedTabs = false
            )
        }
    }

    private fun protectedMemoryTabIds(state: BrowserUiState): Set<String> = buildSet {
        if (state.activeTabId.isNotBlank()) add(state.activeTabId)
        if (state.splitScreen.isActive) {
            if (state.splitScreen.primaryTabId.isNotBlank()) add(state.splitScreen.primaryTabId)
            if (state.splitScreen.secondaryTabId.isNotBlank()) add(state.splitScreen.secondaryTabId)
        }
        state.activeMediaTabId?.let { add(it) }
    }

    fun runAutoMemorySaverPass() {
        val state = _uiState.value
        if (!state.preferences.memorySaverEnabled) return
        val threshold = state.preferences.tabSleepTimeout.durationMillis
        val eligible = com.fevro.browser.engine.TabMemorySaver.findTabsEligibleForSleep(
            tabs = state.tabs,
            protectedTabIds = protectedMemoryTabIds(state),
            idleThresholdMillis = threshold
        )
        if (eligible.isEmpty()) return
        val sleptIds = eligible.map { it.id }.toSet()
        eligible.forEach { tab ->
            sessionManager.hibernateTab(tab.id)
        }
        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map { if (it.id in sleptIds) it.copy(isSleeping = true, isLoading = false) else it },
                activeWebViewPoolCount = sessionManager.activePoolCount()
            )
        }
    }

    fun hibernateBackgroundTabsNow() {
        val state = _uiState.value
        val candidates = com.fevro.browser.engine.TabMemorySaver.findAllBackgroundTabsToSleep(
            tabs = state.tabs,
            protectedTabIds = protectedMemoryTabIds(state)
        )
        if (candidates.isEmpty()) {
            showMessage("No active background tabs to suspend")
            return
        }
        val sleptIds = candidates.map { it.id }.toSet()
        candidates.forEach { tab ->
            sessionManager.hibernateTab(tab.id)
        }
        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map { if (it.id in sleptIds) it.copy(isSleeping = true, isLoading = false) else it },
                activeWebViewPoolCount = sessionManager.activePoolCount()
            )
        }
        val savedMb = com.fevro.browser.engine.TabMemorySaver.estimateSavedMemoryMb(sleptIds.size)
        showMessage("Suspended ${sleptIds.size} ${if (sleptIds.size == 1) "tab" else "tabs"} (~${savedMb} MB freed)")
    }

    fun suspendTab(tabId: String) {
        val state = _uiState.value
        val tab = state.tabs.firstOrNull { it.id == tabId } ?: return
        if (tab.isSleeping) {
            showMessage("Tab is already suspended")
            return
        }
        if (!com.fevro.browser.engine.TabMemorySaver.canSuspendTab(tab, protectedMemoryTabIds(state))) {
            val reason = when {
                tab.id == state.activeTabId -> "Active tab cannot be suspended"
                tab.isPinned -> "Unpin tab first to suspend it"
                tab.isStartPage -> "Start Page does not use web memory"
                else -> "Protected media or split-screen tab cannot be suspended"
            }
            showMessage(reason)
            return
        }
        sessionManager.hibernateTab(tabId)
        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map { if (it.id == tabId) it.copy(isSleeping = true, isLoading = false) else it },
                activeWebViewPoolCount = sessionManager.activePoolCount()
            )
        }
        showMessage("Suspended \"${tab.title.ifBlank { tab.displayHost }}\"")
    }

    fun suspendTabs(tabIds: Set<String>) {
        val state = _uiState.value
        val protectedIds = protectedMemoryTabIds(state)
        val candidates = state.tabs.filter {
            it.id in tabIds && com.fevro.browser.engine.TabMemorySaver.canSuspendTab(it, protectedIds)
        }
        if (candidates.isEmpty()) {
            _uiState.update { it.copy(isTabMultiSelectMode = false, selectedTabIds = emptySet()) }
            showMessage("Selected tabs are already suspended or protected")
            return
        }
        val sleptIds = candidates.map { it.id }.toSet()
        candidates.forEach { sessionManager.hibernateTab(it.id) }
        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map { if (it.id in sleptIds) it.copy(isSleeping = true, isLoading = false) else it },
                isTabMultiSelectMode = false,
                selectedTabIds = emptySet(),
                activeWebViewPoolCount = sessionManager.activePoolCount()
            )
        }
        val savedMb = com.fevro.browser.engine.TabMemorySaver.estimateSavedMemoryMb(sleptIds.size)
        showMessage("Suspended ${sleptIds.size} ${if (sleptIds.size == 1) "tab" else "tabs"} (~${savedMb} MB freed)")
    }

    fun suspendGroupTabs(groupId: String) {
        val state = _uiState.value
        val groupName = state.tabGroups.firstOrNull { it.id == groupId }?.name ?: "group"
        val candidates = com.fevro.browser.engine.TabMemorySaver.findGroupTabsToSleep(
            tabs = state.tabs,
            groupId = groupId,
            protectedTabIds = protectedMemoryTabIds(state)
        )
        if (candidates.isEmpty()) {
            showMessage("No suspendable tabs in \"$groupName\"")
            return
        }
        val sleptIds = candidates.map { it.id }.toSet()
        candidates.forEach { sessionManager.hibernateTab(it.id) }
        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map { if (it.id in sleptIds) it.copy(isSleeping = true, isLoading = false) else it },
                activeWebViewPoolCount = sessionManager.activePoolCount()
            )
        }
        showMessage("Suspended ${sleptIds.size} ${if (sleptIds.size == 1) "tab" else "tabs"} in \"$groupName\"")
    }

    fun wakeTab(tabId: String) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        if (!tab.isSleeping) return
        val now = System.currentTimeMillis()
        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map {
                    if (it.id == tabId) it.copy(isSleeping = false, lastActiveAt = now) else it
                }
            )
        }
        if (!tab.isStartPage && !sessionManager.hasWebView(tabId)) {
            sessionManager.loadUrl(
                tabId = tab.id,
                url = tab.url,
                isIncognito = tab.isIncognito,
                isDesktopMode = tab.isDesktopMode,
                textZoomPercent = tab.textZoomPercent
            )
        }
        _uiState.update { it.copy(activeWebViewPoolCount = sessionManager.activePoolCount()) }
        showMessage("Woke \"${tab.title.ifBlank { tab.displayHost }}\"")
    }

    fun wakeAllSuspendedTabs(isIncognitoSegment: Boolean) {
        val state = _uiState.value
        val activeWsId = state.activeWorkspaceId
        val suspended = state.tabs.filter {
            it.isSleeping &&
                !it.isArchived &&
                it.isIncognito == isIncognitoSegment &&
                (isIncognitoSegment || it.workspaceId == activeWsId)
        }
        if (suspended.isEmpty()) {
            showMessage("No suspended tabs to wake")
            return
        }
        val wakeIds = suspended.map { it.id }.toSet()
        val now = System.currentTimeMillis()
        _uiState.update { s ->
            s.copy(
                tabs = s.tabs.map {
                    if (it.id in wakeIds) it.copy(isSleeping = false, lastActiveAt = now) else it
                }
            )
        }
        showMessage("Marked ${wakeIds.size} ${if (wakeIds.size == 1) "tab" else "tabs"} ready to resume")
    }

    fun setMemorySaverConfig(enabled: Boolean, timeout: TabSleepTimeout) {
        val effectiveEnabled = enabled && timeout != TabSleepTimeout.OFF
        updatePreferences { prefs ->
            prefs.copy(
                memorySaverEnabled = effectiveEnabled,
                tabSleepTimeout = if (effectiveEnabled) timeout else TabSleepTimeout.OFF
            )
        }
        if (effectiveEnabled) {
            runAutoMemorySaverPass()
            showMessage("Memory Saver set to ${timeout.label}")
        } else {
            showMessage("Auto-suspend turned off")
        }
    }

    fun lockIncognitoIfEnabled() {
        val state = _uiState.value
        if (state.preferences.lockIncognitoTabs && state.incognitoTabs.isNotEmpty()) {
            _uiState.update { it.copy(isIncognitoLocked = true) }
        }
    }

    fun unlockIncognitoSession() {
        _uiState.update { it.copy(isIncognitoLocked = false) }
    }

    fun closeAllIncognitoTabsFromLock() {
        val incognitoIds = _uiState.value.incognitoTabs.map { it.id }.toSet()
        _uiState.update { it.copy(isIncognitoLocked = false) }
        if (incognitoIds.isNotEmpty()) {
            closeTabs(incognitoIds)
        }
    }

    fun toggleAutoScroll() {
        val state = _uiState.value
        val tab = state.activeTab ?: return
        if (tab.isStartPage || tab.hasError) {
            showMessage("Open a webpage to use Auto-Scroll")
            return
        }
        if (state.autoScroll.isActive && state.autoScroll.tabId == tab.id) {
            stopAutoScroll()
            return
        }
        val next = AutoScrollState(
            isActive = true,
            tabId = tab.id,
            speedMultiplier = 1.0f,
            isPaused = false,
            reverse = false
        )
        _uiState.update { it.copy(activeSheet = ActiveBottomSheet.NONE, autoScroll = next) }
        sessionManager.setAutoScroll(tab.id, active = true, speedMultiplier = next.speedMultiplier, reverse = next.reverse)
    }

    fun toggleAutoScrollPause() {
        val cur = _uiState.value.autoScroll
        if (!cur.isActive) return
        val next = cur.copy(isPaused = !cur.isPaused)
        _uiState.update { it.copy(autoScroll = next) }
        sessionManager.setAutoScroll(
            cur.tabId,
            active = !next.isPaused,
            speedMultiplier = next.speedMultiplier,
            reverse = next.reverse
        )
    }

    fun autoScrollFaster() {
        val cur = _uiState.value.autoScroll
        if (!cur.isActive) return
        val nextSpeed = com.fevro.browser.engine.TabMemorySaver.nextFasterSpeed(cur.speedMultiplier)
        val next = cur.copy(speedMultiplier = nextSpeed, isPaused = false)
        _uiState.update { it.copy(autoScroll = next) }
        sessionManager.setAutoScroll(cur.tabId, active = true, speedMultiplier = nextSpeed, reverse = next.reverse)
    }

    fun autoScrollSlower() {
        val cur = _uiState.value.autoScroll
        if (!cur.isActive) return
        val nextSpeed = com.fevro.browser.engine.TabMemorySaver.nextSlowerSpeed(cur.speedMultiplier)
        val next = cur.copy(speedMultiplier = nextSpeed, isPaused = false)
        _uiState.update { it.copy(autoScroll = next) }
        sessionManager.setAutoScroll(cur.tabId, active = true, speedMultiplier = nextSpeed, reverse = next.reverse)
    }

    fun toggleAutoScrollDirection() {
        val cur = _uiState.value.autoScroll
        if (!cur.isActive) return
        val next = cur.copy(reverse = !cur.reverse, isPaused = false)
        _uiState.update { it.copy(autoScroll = next) }
        sessionManager.setAutoScroll(cur.tabId, active = true, speedMultiplier = next.speedMultiplier, reverse = next.reverse)
    }

    fun stopAutoScroll() {
        val cur = _uiState.value.autoScroll
        if (!cur.isActive) return
        sessionManager.setAutoScroll(cur.tabId, active = false, speedMultiplier = cur.speedMultiplier, reverse = cur.reverse)
        _uiState.update { it.copy(autoScroll = AutoScrollState()) }
    }

    // ─── Wave 4: Site Notes & Page Quote Clipper ───────────────────────────────

    fun openSiteNotes(hostOverride: String? = null) {
        val activeTab = _uiState.value.activeTab
        val host = hostOverride ?: activeTab?.takeIf { !it.isStartPage }?.displayHost
        val normalized = com.fevro.browser.data.SiteNoteItem.normalizeHostKey(host)
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                activeOverlay = ActiveOverlay.SITE_NOTES,
                activeSiteNotesHost = normalized
            )
        }
    }

    fun saveSiteNoteBody(host: String, body: String) {
        val next = com.fevro.browser.data.SiteNoteStore.upsertBody(_uiState.value.siteNotes, host, body)
        _uiState.update { it.copy(siteNotes = next) }
        viewModelScope.launch(Dispatchers.IO) { siteNoteStore.saveNotes(next) }
        showMessage("Note saved")
    }

    fun clipActivePageSelectionToNotes() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.hasError) {
            showMessage("Open a webpage to clip text")
            return
        }
        sessionManager.readSelectedText(tab.id) { selected ->
            if (selected.isBlank()) {
                showMessage("Select text on the page first")
            } else {
                addQuoteToSiteNotes(host = tab.displayHost, quote = selected, sourceUrl = tab.url)
            }
        }
    }

    private fun addQuoteToSiteNotes(host: String?, quote: String, sourceUrl: String) {
        val next = com.fevro.browser.data.SiteNoteStore.addHighlight(
            existing = _uiState.value.siteNotes,
            rawHost = host,
            quote = quote,
            sourceUrl = sourceUrl
        )
        _uiState.update { it.copy(siteNotes = next) }
        viewModelScope.launch(Dispatchers.IO) { siteNoteStore.saveNotes(next) }
        showMessage("Clipped to Site Notes")
    }

    fun highlightQuoteOnActivePage(quote: String) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        _uiState.update { it.copy(activeOverlay = ActiveOverlay.NONE) }
        sessionManager.highlightQuoteOnPage(tab.id, quote) { found ->
            if (!found) showMessage("Quote not found on current page")
        }
    }

    fun deleteSiteNoteHighlight(host: String, clipId: String) {
        val next = com.fevro.browser.data.SiteNoteStore.removeHighlight(_uiState.value.siteNotes, host, clipId)
        _uiState.update { it.copy(siteNotes = next) }
        viewModelScope.launch(Dispatchers.IO) { siteNoteStore.saveNotes(next) }
    }

    fun deleteSiteNote(host: String) {
        val next = com.fevro.browser.data.SiteNoteStore.deleteNote(_uiState.value.siteNotes, host)
        _uiState.update { it.copy(siteNotes = next) }
        viewModelScope.launch(Dispatchers.IO) { siteNoteStore.saveNotes(next) }
        showMessage("Note deleted")
    }

    // ─── Wave 4: Split-Screen Dual WebView ─────────────────────────────────────

    private fun visibleSplitTabIds(split: SplitScreenState = _uiState.value.splitScreen): Set<String> {
        return if (split.isActive) {
            setOf(split.primaryTabId, split.secondaryTabId).filter { it.isNotBlank() }.toSet()
        } else {
            emptySet()
        }
    }

    fun toggleSplitScreen() {
        if (_uiState.value.splitScreen.isActive) {
            exitSplitScreen()
        } else {
            enterSplitScreen()
        }
    }

    fun enterSplitScreen(secondaryTabId: String? = null) {
        val state = _uiState.value
        val primary = state.activeTab ?: return
        val chosenSecondary = secondaryTabId
            ?.takeIf { sid -> sid != primary.id && state.tabs.any { it.id == sid && !it.isArchived } }
            ?: state.tabs.firstOrNull { it.id != primary.id && !it.isArchived && it.isIncognito == primary.isIncognito }?.id
            ?: createNewTab(url = "", isIncognito = primary.isIncognito, switchToTab = false).id

        val split = SplitScreenState(
            isActive = true,
            primaryTabId = primary.id,
            secondaryTabId = chosenSecondary,
            splitRatio = 0.5f
        )
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                activeOverlay = ActiveOverlay.NONE,
                activeTabId = primary.id,
                splitScreen = split
            )
        }
        sessionManager.pauseInactiveTabs(primary.id, visibleSplitTabIds(split))
    }

    fun exitSplitScreen() {
        val activeId = _uiState.value.activeTabId
        _uiState.update { it.copy(splitScreen = SplitScreenState()) }
        sessionManager.pauseInactiveTabs(activeId)
    }

    fun updateSplitRatio(ratio: Float) {
        _uiState.update { state ->
            if (!state.splitScreen.isActive) state
            else state.copy(splitScreen = state.splitScreen.copy(splitRatio = ratio.coerceIn(0.25f, 0.75f)))
        }
    }

    fun swapSplitPanes() {
        _uiState.update { state ->
            val sp = state.splitScreen
            if (!sp.isActive) state
            else state.copy(
                splitScreen = sp.copy(
                    primaryTabId = sp.secondaryTabId,
                    secondaryTabId = sp.primaryTabId
                )
            )
        }
    }

    fun focusSplitPaneTab(tabId: String) {
        val state = _uiState.value
        if (state.activeTabId == tabId) return
        val tab = state.tabs.firstOrNull { it.id == tabId } ?: return
        _uiState.update {
            it.copy(
                activeTabId = tabId,
                autofillMatchesForActiveTab = emptyList()
            )
        }
        sessionManager.syncCookiePolicyForActiveTab(tab.isIncognito)
        sessionManager.pauseInactiveTabs(tabId, visibleSplitTabIds())
    }

    fun pickSecondarySplitTab(tabId: String) {
        val state = _uiState.value
        val sp = state.splitScreen
        if (!sp.isActive || tabId == sp.primaryTabId) return
        val updated = sp.copy(secondaryTabId = tabId)
        _uiState.update { it.copy(splitScreen = updated, activeTabId = tabId) }
        sessionManager.pauseInactiveTabs(tabId, visibleSplitTabIds(updated))
    }

    fun openNewSecondarySplitTab() {
        val isIncognito = _uiState.value.activeTab?.isIncognito == true
        val newTab = createNewTab(url = "", isIncognito = isIncognito, switchToTab = false)
        pickSecondarySplitTab(newTab.id)
        openOmnibox()
    }

    fun goBackInTab(tabId: String) {
        sessionManager.goBack(tabId)
    }

    fun reloadTab(tabId: String) {
        sessionManager.reload(tabId)
    }

    private fun appendDevConsoleEntry(tabId: String, entry: DevConsoleEntry) {
        _uiState.update { state ->
            val current = state.devConsoleEntriesByTab[tabId].orEmpty()
            val next = (current + entry).takeLast(150)
            state.copy(devConsoleEntriesByTab = state.devConsoleEntriesByTab + (tabId to next))
        }
    }

    fun exportSettingsBackupJson(): String {
        return SettingsBackupHelper.exportToJson(_uiState.value.preferences)
    }

    fun importSettingsBackupJson(rawJson: String) {
        val current = _uiState.value.preferences
        val restored = SettingsBackupHelper.importFromJson(rawJson, current)
        if (restored == null) {
            showMessage("Invalid Fevro settings backup file")
            return
        }
        updatePreferences { restored }
        showMessage("Browser settings restored from backup")
    }

    // --- Wave 2: Userscripts & Custom CSS, Per-Tab Mute, QR Share, Snapshot, Quick Scroll ---

    fun openUserScripts() {
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                activeOverlay = ActiveOverlay.USERSCRIPTS
            )
        }
    }

    fun toggleUserScriptRule(ruleId: String) {
        val next = _uiState.value.userScriptRules.map { rule ->
            if (rule.id == ruleId) rule.copy(enabled = !rule.enabled) else rule
        }
        commitUserScriptRules(next)
    }

    fun saveUserScriptRule(
        existingId: String?,
        name: String,
        hostPattern: String,
        type: com.fevro.browser.data.UserScriptType,
        code: String
    ) {
        val cleanName = name.trim().take(80)
        val cleanCode = code.trim().take(com.fevro.browser.data.UserScriptStore.MAX_CODE_CHARS)
        if (cleanName.isEmpty() || cleanCode.isEmpty()) {
            showMessage("Name and code are required")
            return
        }
        val cleanHost = hostPattern.trim().ifBlank { "*" }.take(200)
        val current = _uiState.value.userScriptRules
        val next = if (existingId != null && current.any { it.id == existingId }) {
            current.map { rule ->
                if (rule.id == existingId) {
                    rule.copy(name = cleanName, hostPattern = cleanHost, type = type, code = cleanCode)
                } else rule
            }
        } else {
            current + com.fevro.browser.data.UserScriptRule(
                name = cleanName,
                hostPattern = cleanHost,
                type = type,
                code = cleanCode,
                enabled = true,
                isBuiltIn = false
            )
        }
        commitUserScriptRules(next)
        showMessage("Rule saved")
    }

    fun deleteUserScriptRule(ruleId: String) {
        val next = _uiState.value.userScriptRules.filterNot { it.id == ruleId && !it.isBuiltIn }
        commitUserScriptRules(next)
        showMessage("Rule deleted")
    }

    private fun commitUserScriptRules(rules: List<com.fevro.browser.data.UserScriptRule>) {
        sessionManager.updateUserScriptRules(rules)
        _uiState.update { it.copy(userScriptRules = rules) }
        viewModelScope.launch(Dispatchers.IO) {
            userScriptStore.saveRules(rules)
        }
        // Apply immediately to active tab if on a live webpage
        val active = _uiState.value.activeTab
        if (active != null && !active.isStartPage && !active.hasError) {
            val host = SwiftShieldEngine.normalizeHost(active.url).ifBlank { active.displayHost }
            val script = com.fevro.browser.data.UserScriptStore.buildInjectionScript(rules, host)
            if (!script.isNullOrBlank()) {
                sessionManager.evaluateDevToolsJs(active.id, script) { }
            }
        }
    }

    fun toggleMuteTab(tabId: String) {
        val target = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val nextMuted = !target.isMuted
        sessionManager.setTabMuted(tabId, nextMuted)
        _uiState.update { state ->
            state.copy(
                tabs = state.tabs.map { if (it.id == tabId) it.copy(isMuted = nextMuted) else it }
            )
        }
        showMessage(if (nextMuted) "Tab muted" else "Tab unmuted")
    }

    fun scrollActivePageToEdge(toBottom: Boolean) {
        val active = _uiState.value.activeTab ?: return
        if (active.isStartPage || active.hasError) return
        sessionManager.scrollWebViewToEdge(active.id, toBottom)
    }

    fun scrollActivePageByScreen(scrollDown: Boolean) {
        val active = _uiState.value.activeTab ?: return
        if (active.isStartPage || active.hasError) return
        sessionManager.scrollWebViewByPage(active.id, scrollDown)
    }

    fun openQrShareForActiveTab() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.url.isBlank()) {
            showMessage("Open a webpage to share as QR")
            return
        }
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                qrSharePayload = tab.url to tab.title.ifBlank { tab.displayHost }
            )
        }
    }

    fun dismissQrShare() {
        _uiState.update { it.copy(qrSharePayload = null) }
    }

    fun captureAndShareActivePageSnapshot(activityContext: Context) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.hasError) {
            showMessage("Open a webpage to capture a snapshot")
            return
        }
        _uiState.update { it.copy(activeSheet = ActiveBottomSheet.NONE) }
        val bitmap = sessionManager.captureTabSnapshot(tab.id)
        if (bitmap == null) {
            showMessage("Could not capture page snapshot")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val outFile = runCatching {
                val dir = java.io.File(activityContext.cacheDir, "snapshots").apply { mkdirs() }
                // Clean old snapshots older than 1 hour
                val cutoff = System.currentTimeMillis() - 3_600_000L
                dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
                val file = java.io.File(dir, "fevro_page_${System.currentTimeMillis()}.png")
                java.io.FileOutputStream(file).use { fos ->
                    bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 95, fos)
                }
                bitmap.recycle()
                file
            }.getOrNull()

            kotlinx.coroutines.withContext(Dispatchers.Main) {
                if (outFile == null) {
                    showMessage("Could not save page snapshot")
                    return@withContext
                }
                val shared = runCatching {
                    val uri = androidx.core.content.FileProvider.getUriForFile(
                        activityContext,
                        "${activityContext.packageName}.fileprovider",
                        outFile
                    )
                    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(android.content.Intent.EXTRA_STREAM, uri)
                        putExtra(android.content.Intent.EXTRA_SUBJECT, tab.title.ifBlank { tab.displayHost })
                        putExtra(android.content.Intent.EXTRA_TEXT, tab.url)
                        addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    activityContext.startActivity(
                        android.content.Intent.createChooser(intent, "Share Page Snapshot")
                    )
                    true
                }.getOrDefault(false)
                if (!shared) {
                    showMessage("Could not share page snapshot")
                }
            }
        }
    }

    // --- Wave 3: Element Zapper, Media Speed/Seek, .mht Web Archives, Page Media Extractor ---

    fun startElementZapperForActiveTab() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.hasError || !tab.url.startsWith("http", ignoreCase = true)) {
            showMessage("Open a webpage to block elements")
            return
        }
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                activeOverlay = ActiveOverlay.NONE,
                elementZapper = ElementZapperState(isActive = true, tabId = tab.id)
            )
        }
        sessionManager.setElementZapperEnabled(tab.id, true)
    }

    fun zapperSelectParent() {
        val z = _uiState.value.elementZapper
        if (!z.isActive || z.tabId.isBlank()) return
        sessionManager.zapperSelectParent(z.tabId)
    }

    fun zapperHideSelected() {
        val z = _uiState.value.elementZapper
        if (!z.isActive || z.tabId.isBlank() || z.selectedSelector.isBlank()) return
        sessionManager.zapperHideSelected(z.tabId)
    }

    fun zapperBlockSelectedPermanently() {
        val state = _uiState.value
        val z = state.elementZapper
        if (!z.isActive || z.tabId.isBlank() || z.selectedSelector.isBlank()) return
        val tab = state.tabs.firstOrNull { it.id == z.tabId } ?: return
        val host = SwiftShieldEngine.normalizeHost(tab.url).ifBlank { tab.displayHost }
        val css = com.fevro.browser.engine.ElementZapperScripts.buildPermanentBlockCss(z.selectedSelector)
        if (host.isBlank() || css == null) {
            showMessage("Cannot block this element permanently")
            return
        }
        sessionManager.zapperHideSelected(z.tabId)
        val shortSel = z.selectedSelector.take(36)
        saveUserScriptRule(
            existingId = null,
            name = "Block $shortSel",
            hostPattern = host,
            type = com.fevro.browser.data.UserScriptType.CSS,
            code = css
        )
        showMessage("Element blocked on $host")
    }

    fun zapperUndoHide() {
        val z = _uiState.value.elementZapper
        if (!z.isActive || z.tabId.isBlank()) return
        sessionManager.zapperUndoHide(z.tabId)
    }

    fun exitElementZapper() {
        val z = _uiState.value.elementZapper
        if (z.tabId.isNotBlank()) {
            sessionManager.setElementZapperEnabled(z.tabId, false)
        }
        _uiState.update { it.copy(elementZapper = ElementZapperState()) }
    }

    fun setActiveMediaPlaybackRate(rate: Float) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.hasError) return
        val clamped = rate.coerceIn(0.25f, 4.0f)
        sessionManager.setMediaPlaybackRate(tab.id, clamped)
        updateTab(tab.id) { it.copy(mediaPlaybackRate = clamped) }
        showMessage("Speed ${com.fevro.browser.engine.ElementZapperScripts.formatSpeedLabel(clamped)}")
    }

    fun cycleActiveMediaPlaybackRate() {
        val tab = _uiState.value.activeTab ?: return
        val next = com.fevro.browser.engine.ElementZapperScripts.nextSpeedPreset(tab.mediaPlaybackRate)
        setActiveMediaPlaybackRate(next)
    }

    fun seekActiveWebMedia(deltaSeconds: Int) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.hasError) return
        sessionManager.seekWebMedia(tab.id, deltaSeconds)
    }

    fun saveActivePageWebArchive() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.hasError || !tab.url.startsWith("http", ignoreCase = true)) {
            showMessage("Open a webpage to save offline")
            return
        }
        _uiState.update { it.copy(activeSheet = ActiveBottomSheet.NONE) }
        val targetFile = webArchiveStore.allocateArchiveFile(tab.title.ifBlank { tab.displayHost })
        val host = SwiftShieldEngine.normalizeHost(tab.url).ifBlank { tab.displayHost }
        sessionManager.saveWebArchive(tab.id, targetFile) { savedFile ->
            if (savedFile == null) {
                showMessage("Could not save offline page")
                return@saveWebArchive
            }
            viewModelScope.launch(Dispatchers.IO) {
                val updated = webArchiveStore.registerArchive(
                    title = tab.title.ifBlank { host },
                    url = tab.url,
                    host = host,
                    file = savedFile
                )
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    _uiState.update { it.copy(webArchives = updated) }
                    showMessage("Saved offline page")
                }
            }
        }
    }

    fun openWebArchive(item: com.fevro.browser.data.WebArchiveItem) {
        val file = webArchiveStore.resolveArchiveFile(item.fileName)
        if (file == null || !file.exists()) {
            showMessage("Archive file missing")
            deleteWebArchive(item.id)
            return
        }
        val active = _uiState.value.activeTab ?: createNewTab(isIncognito = false)
        val targetTab = if (active.isStartPage) active else createNewTab(isIncognito = active.isIncognito)
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.NONE,
                activeSheet = ActiveBottomSheet.NONE
            )
        }
        updateTab(targetTab.id) {
            it.copy(
                url = item.url.ifBlank { "file://${file.name}" },
                title = item.title,
                isLoading = false,
                hasError = false,
                isOfflineError = false
            )
        }
        sessionManager.loadWebArchiveFile(
            tabId = targetTab.id,
            isIncognito = targetTab.isIncognito,
            isDesktopMode = targetTab.isDesktopMode,
            textZoomPercent = targetTab.textZoomPercent,
            archiveFile = file
        )
    }

    fun shareWebArchive(activityContext: Context, item: com.fevro.browser.data.WebArchiveItem) {
        val file = webArchiveStore.resolveArchiveFile(item.fileName)
        if (file == null || !file.exists()) {
            showMessage("Archive file missing")
            return
        }
        val shared = runCatching {
            val uri = androidx.core.content.FileProvider.getUriForFile(
                activityContext,
                "${activityContext.packageName}.fileprovider",
                file
            )
            val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "multipart/related"
                putExtra(android.content.Intent.EXTRA_STREAM, uri)
                putExtra(android.content.Intent.EXTRA_SUBJECT, item.title)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            activityContext.startActivity(
                android.content.Intent.createChooser(intent, "Share Offline Page")
            )
            true
        }.getOrDefault(false)
        if (!shared) {
            showMessage("Could not share archive")
        }
    }

    fun deleteWebArchive(id: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = webArchiveStore.deleteArchive(id)
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                _uiState.update { it.copy(webArchives = updated) }
            }
        }
    }

    fun clearAllWebArchives() {
        viewModelScope.launch(Dispatchers.IO) {
            val updated = webArchiveStore.clearAllArchives()
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                _uiState.update { it.copy(webArchives = updated) }
                showMessage("Offline pages cleared")
            }
        }
    }

    fun openPageMediaExtractor() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.hasError || !tab.url.startsWith("http", ignoreCase = true)) {
            showMessage("Open a webpage to inspect media")
            return
        }
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.NONE,
                activeOverlay = ActiveOverlay.PAGE_MEDIA,
                extractedPageMedia = emptyList(),
                isExtractingPageMedia = true
            )
        }
        sessionManager.extractPageMedia(tab.id) { media ->
            _uiState.update {
                it.copy(
                    extractedPageMedia = media,
                    isExtractingPageMedia = false
                )
            }
        }
    }

    fun refreshPageMediaExtractor() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage || tab.hasError) return
        _uiState.update { it.copy(isExtractingPageMedia = true) }
        sessionManager.extractPageMedia(tab.id) { media ->
            _uiState.update {
                it.copy(
                    extractedPageMedia = media,
                    isExtractingPageMedia = false
                )
            }
        }
    }

    fun downloadExtractedMedia(media: com.fevro.browser.engine.ExtractedPageMedia) {
        val mime = when (media.kind) {
            com.fevro.browser.engine.ExtractedMediaKind.IMAGE -> "image/*"
            com.fevro.browser.engine.ExtractedMediaKind.VIDEO -> "video/*"
            com.fevro.browser.engine.ExtractedMediaKind.AUDIO -> "audio/*"
        }
        startManualDownload(url = media.url, mimeType = mime)
    }

    fun printActivePage(activityContext: Context) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        _uiState.update { it.copy(activeSheet = ActiveBottomSheet.NONE) }
        sessionManager.printCurrentPage(activityContext, tab.id, tab.title)
    }

    /** Chrome/Safari-inspired one-tap web page translator */
    fun translateActivePage() {
        val state = _uiState.value
        val tab = state.activeTab ?: return
        if (tab.isStartPage || !tab.url.startsWith("http")) return
        val selectedLang = AppLanguage.fromTag(state.preferences.appLanguageTag)
        val effectiveLang = AppLanguage.resolveEffective(selectedLang)
        val targetCode = AppLanguage.translateTargetCode(selectedLang)
        val translatedUrl = if (com.fevro.browser.data.RegionDetector.isChinaMainland) {
            "https://cn.bing.com/translator/?text=${Uri.encode(tab.url)}"
        } else {
            "https://translate.google.com/translate?sl=auto&tl=$targetCode&u=${Uri.encode(tab.url)}"
        }
        navigateActiveTab(translatedUrl)
        showMessage("${effectiveLang.nativeName} • Translate")
    }

    /** Arc/Brave-inspired one-tap mode switch between Standard and Incognito right from Start Page */
    fun switchBrowsingMode(incognito: Boolean) {
        val state = _uiState.value
        val currentIsStart = state.activeTab?.isStartPage == true
        val existing = state.tabs.lastOrNull { it.isIncognito == incognito }
        if (existing != null) {
            val hint = if (currentIsStart && existing.isStartPage) 0 else null
            selectTab(existing.id, directionHint = hint)
        } else {
            createNewTab(isIncognito = incognito, switchToTab = true)
        }
    }

    /** Vivaldi/Opera-inspired quick Search Engine cycler directly from the Start Page search pill */
    fun cycleSearchEngine() {
        val state = _uiState.value
        val engines = state.searchEngines
        if (engines.size <= 1) return
        val currentIdx = engines.indexOfFirst { it.id == state.activeSearchEngine.id }.coerceAtLeast(0)
        val nextEngine = engines[(currentIdx + 1) % engines.size]
        selectDefaultSearchEngine(nextEngine.id)
        showMessage("Search engine: ${nextEngine.name}")
    }

    @Volatile
    private var lastPageErrorElapsedMs: Long = 0L

    private fun hadRecentSiteError(): Boolean {
        val prev = lastPageErrorElapsedMs
        if (prev == 0L) return false
        return (SystemClock.elapsedRealtime() - prev) in 0L..120_000L
    }

    /** DuckDuckGo-inspired Privacy Burn: closes all tabs and wipes history, cache, and cookies */
    fun burnSessionData(source: String = "burn") {
        val state = _uiState.value
        analyticsTracker.recordClearDataContext(
            source = source,
            hadRecentError = hadRecentSiteError(),
            sessionPages = state.history.size.coerceAtLeast(state.tabs.count { !it.isStartPage }),
            isIncognito = state.activeTab?.isIncognito == true
        )
        closedTabUndoBuffer.clear()
        state.tabs.forEach { sessionManager.destroyTab(it.id) }
        BrowserMediaHub.stopMedia(getApplication())
        sessionManager.clearAllBrowserCacheAndCookies(clearCookies = true)
        sessionManager.purgeIncognitoSessionData()
        downloadEngine.purgeIncognitoDownloads()

        val freshTab = TabSession(
            orderIndex = 0,
            isDesktopMode = state.preferences.defaultDesktopMode,
            textZoomPercent = state.preferences.defaultTextZoomPercent
        )
        _uiState.update {
            it.copy(
                tabs = listOf(freshTab),
                tabGroups = emptyList(),
                activeTabId = freshTab.id,
                activeOverlay = ActiveOverlay.NONE,
                activeSheet = ActiveBottomSheet.NONE,
                findInPage = FindInPageState(),
                isTabMultiSelectMode = false,
                selectedTabIds = emptySet(),
                isChromeVisible = true,
                snackbarMessage = "Tabs and browsing data burned",
                canUndoClosedTabs = false
            )
        }
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearAllHistory()
            repository.clearSearchHistory()
            repository.clearAllSiteTrackerStats()
        }
        sessionManager.prewarm()
    }

    // --- Bookmarks, Speed Dial, History, Downloads ---

    fun toggleBookmarkActiveTab(pinToSpeedDial: Boolean = false) {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        viewModelScope.launch {
            val existing = _uiState.value.bookmarks.firstOrNull { it.url == tab.url }
            if (existing != null && !pinToSpeedDial) {
                repository.deleteBookmarkByUrl(tab.url)
                showMessage("Removed bookmark")
            } else {
                repository.upsertBookmark(
                    title = tab.title,
                    url = tab.url,
                    folder = if (pinToSpeedDial) "Speed Dial" else "General",
                    isSpeedDial = pinToSpeedDial || (existing?.isSpeedDial == true)
                )
                showMessage(if (pinToSpeedDial) "Pinned to Speed Dial" else "Saved to Bookmarks")
            }
        }
    }

    fun saveCustomBookmark(title: String, url: String, folder: String, isSpeedDial: Boolean) {
        val normalized = resolveInputToUrl(url)
        viewModelScope.launch {
            repository.upsertBookmark(
                title = title.ifBlank { normalized },
                url = normalized,
                folder = folder.ifBlank { "General" },
                isSpeedDial = isSpeedDial
            )
            showMessage(if (isSpeedDial) "Shortcut saved" else "Bookmark saved")
        }
    }

    fun updateSpeedDial(bookmark: BookmarkEntity, title: String, url: String) {
        val normalized = resolveInputToUrl(url)
        viewModelScope.launch {
            repository.updateBookmark(
                bookmark = bookmark,
                title = title.trim().ifBlank { normalized },
                url = normalized
            )
            showMessage("Shortcut updated")
        }
    }

    fun toggleSpeedDialPin(bookmark: BookmarkEntity) {
        viewModelScope.launch { repository.toggleSpeedDial(bookmark) }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch { repository.deleteBookmark(id) }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch { repository.deleteHistoryItem(id) }
    }

    // --- Most Visited Sites Actions ---

    fun pinMostVisitedSite(site: MostVisitedSite) {
        viewModelScope.launch {
            repository.upsertBookmark(
                title = site.title.ifBlank { site.host },
                url = site.url,
                folder = "Speed Dial",
                isSpeedDial = true
            )
            showMessage("Pinned ${site.title.ifBlank { site.host }} to Favorites")
        }
    }

    fun dismissMostVisitedHost(host: String) {
        val norm = SwiftShieldEngine.normalizeHost(host)
        if (norm.isBlank()) return
        lastDismissedMostVisitedHost = norm
        viewModelScope.launch {
            repository.preferencesStore.update { prefs ->
                prefs.copy(dismissedMostVisitedHosts = prefs.dismissedMostVisitedHosts + norm)
            }
        }
        _uiState.update {
            it.copy(
                snackbarMessage = "Dismissed $norm from Most Visited",
                canUndoClosedTabs = false,
                canUndoDismissedMostVisited = true
            )
        }
    }

    fun undoDismissMostVisited() {
        val host = lastDismissedMostVisitedHost ?: return
        lastDismissedMostVisitedHost = null
        viewModelScope.launch {
            repository.preferencesStore.update { prefs ->
                prefs.copy(dismissedMostVisitedHosts = prefs.dismissedMostVisitedHosts - host)
            }
        }
        clearSnackbar()
    }

    fun restoreAllDismissedMostVisited() {
        lastDismissedMostVisitedHost = null
        viewModelScope.launch {
            repository.preferencesStore.update { prefs ->
                prefs.copy(dismissedMostVisitedHosts = emptySet())
            }
            showMessage("Restored all Most Visited sites")
        }
    }

    private fun computeMostVisitedSites(
        history: List<com.fevro.browser.data.HistoryEntity>,
        dismissedHosts: Set<String>,
        searchEngines: List<SearchEngine> = _uiState.value.searchEngines
    ): List<MostVisitedSite> {
        if (history.isEmpty()) return emptyList()
        val configuredSearchHosts = searchEngines.mapNotNull { engine ->
            val h = SwiftShieldEngine.normalizeHost(engine.searchUrlTemplate)
            // Keep Wikipedia articles eligible unless the URL is a search query page
            if (h.isBlank() || h.endsWith("wikipedia.org")) null else h
        }.toSet()

        val grouped = LinkedHashMap<String, MutableList<com.fevro.browser.data.HistoryEntity>>()
        for (entry in history) {
            val host = SwiftShieldEngine.normalizeHost(entry.url)
            if (host.isBlank() || host in dismissedHosts) continue
            if (isSearchEngineEntry(host, entry.url, configuredSearchHosts)) continue
            grouped.getOrPut(host) { mutableListOf() }.add(entry)
        }
        return grouped.entries.map { (host, visits) ->
            val latest = visits.maxByOrNull { it.visitedAt } ?: visits.first()
            val cleanTitle = latest.title
                .takeIf { it.isNotBlank() && !it.startsWith("http://", true) && !it.startsWith("https://", true) }
                ?: host
            MostVisitedSite(
                host = host,
                url = latest.url,
                title = cleanTitle,
                visitCount = visits.size,
                lastVisitedAt = latest.visitedAt
            )
        }
            .sortedWith(compareByDescending<MostVisitedSite> { it.visitCount }.thenByDescending { it.lastVisitedAt })
            .take(10)
    }

    private fun isSearchEngineEntry(
        host: String,
        url: String,
        configuredSearchHosts: Set<String>
    ): Boolean {
        val h = host.lowercase()
        val u = url.lowercase()
        if (h in configuredSearchHosts) return true
        if (h in SEARCH_ENGINE_EXACT_HOSTS) return true
        if (SEARCH_ENGINE_DOMAIN_PREFIXES.any { prefix -> h == prefix || h.startsWith("$prefix.") || h.contains(".$prefix.") }) {
            return true
        }
        // Exclude Wikipedia search results pages while keeping normal Wikipedia articles
        if (h.endsWith("wikipedia.org") && (u.contains("search=") || u.contains("special:search"))) {
            return true
        }
        return false
    }

    fun clearBrowsingData(
        clearHistory: Boolean,
        clearCache: Boolean,
        clearCookies: Boolean,
        sinceMillis: Long = 0L,
        source: String = "settings_clear"
    ) {
        val state = _uiState.value
        analyticsTracker.recordClearDataContext(
            source = source,
            hadRecentError = hadRecentSiteError(),
            sessionPages = state.history.size.coerceAtLeast(state.tabs.count { !it.isStartPage }),
            isIncognito = state.activeTab?.isIncognito == true
        )
        viewModelScope.launch {
            if (clearHistory) {
                if (sinceMillis > 0L) {
                    repository.clearHistorySince(sinceMillis)
                } else {
                    repository.clearAllHistory()
                    repository.clearSearchHistory()
                    repository.clearAllSiteTrackerStats()
                }
            }
            if (clearCache || clearCookies) {
                sessionManager.clearAllBrowserCacheAndCookies(clearCookies = clearCookies)
            }
            showMessage("Browsing data cleared")
        }
    }

    fun startManualDownload(url: String, mimeType: String? = null) {
        val state = _uiState.value
        val resolved = resolveInputToUrl(url).trim()
        if (!resolved.startsWith("http://", ignoreCase = true) && !resolved.startsWith("https://", ignoreCase = true)) {
            showMessage("Only HTTP/HTTPS links can be downloaded")
            return
        }
        if (state.preferences.safeBrowsingWarningsEnabled) {
            val threat = SafeBrowsingGuard.evaluateUrl(resolved)
            if (threat != null) {
                showMessage("Download blocked for your safety: ${threat.title}")
                return
            }
        }
        val isIncognito = state.activeTab?.isIncognito == true
        val guessed = android.webkit.URLUtil.guessFileName(resolved, null, mimeType)
        val requiresExplicitConfirm = state.preferences.askBeforeDownloading ||
            BrowserEngineGuards.isDangerousExecutableDownload(guessed, mimeType)
        if (requiresExplicitConfirm) {
            _uiState.update {
                it.copy(
                    pendingDownloadConfirmation = PendingDownloadConfirmation(
                        url = resolved,
                        suggestedFileName = guessed,
                        userAgent = null,
                        contentDisposition = null,
                        mimeType = mimeType,
                        isIncognito = isIncognito
                    )
                )
            }
            return
        }
        downloadEngine.startDownload(
            url = resolved,
            mimeType = mimeType,
            isIncognito = isIncognito,
            onStarted = { fileName ->
                val isApk = isApkDownload(fileName, mimeType.orEmpty())
                analyticsTracker.recordDownloadStarted(
                    fileName = fileName,
                    mimeType = mimeType.orEmpty(),
                    isApk = isApk,
                    isIncognito = isIncognito
                )
                showMessage("Downloading $fileName")
            },
            onPausedForWifi = { fileName ->
                showMessage("Paused $fileName — waiting for Wi-Fi")
            }
        )
    }

    fun confirmPendingDownload() {
        val pending = _uiState.value.pendingDownloadConfirmation ?: return
        _uiState.update { it.copy(pendingDownloadConfirmation = null) }
        downloadEngine.startDownload(
            url = pending.url,
            userAgent = pending.userAgent,
            contentDisposition = pending.contentDisposition,
            mimeType = pending.mimeType,
            isIncognito = pending.isIncognito,
            onStarted = { fileName ->
                val isApk = isApkDownload(fileName, pending.mimeType.orEmpty())
                analyticsTracker.recordDownloadStarted(
                    fileName = fileName,
                    mimeType = pending.mimeType.orEmpty(),
                    isApk = isApk,
                    isIncognito = pending.isIncognito
                )
                showMessage("Downloading $fileName")
            },
            onPausedForWifi = { fileName ->
                showMessage("Paused $fileName — waiting for Wi-Fi")
            }
        )
    }

    fun dismissPendingDownload() {
        _uiState.update { it.copy(pendingDownloadConfirmation = null) }
    }

    fun pauseDownload(id: Long) {
        downloadEngine.pauseDownload(id)
    }

    fun pauseAllDownloads() {
        downloadEngine.pauseAllDownloads()
        showMessage("Paused all active downloads")
    }

    fun resumeDownload(id: Long) {
        downloadEngine.resumeDownload(id)
    }

    fun resumeAllDownloads() {
        downloadEngine.resumeAllDownloads()
        showMessage("Resumed paused downloads")
    }

    fun cancelDownload(id: Long) {
        downloadEngine.cancelDownload(id)
    }

    fun deleteDownloadRecord(id: Long, deleteLocalFile: Boolean = true) {
        downloadEngine.deleteDownload(id, deleteLocalFile = deleteLocalFile)
        showMessage(if (deleteLocalFile) "Deleted file and record" else "Removed from downloads list")
    }

    fun clearCompletedDownloads() {
        downloadEngine.clearCompletedDownloads()
        showMessage("Cleared completed download entries")
    }

    fun clearFailedDownloads() {
        downloadEngine.clearFailedDownloads()
        showMessage("Cleared failed and cancelled entries")
    }

    fun clearDownloadRecords() {
        downloadEngine.clearFinishedDownloads()
        showMessage("Cleared finished downloads")
    }

    fun openDownloadedFile(activityContext: Context, item: com.fevro.browser.data.DownloadEntity) {
        val isPdf = item.fileName.endsWith(".pdf", ignoreCase = true) ||
            item.mimeType.equals("application/pdf", ignoreCase = true)
        if (isPdf) {
            val uri = downloadEngine.resolveShareableUri(activityContext, item.localPath)
            if (uri != null) {
                openPdfInViewer(uri.toString(), item.fileName)
                return
            }
        }
        val opened = downloadEngine.openDownloadedFile(activityContext, item)
        if (!opened) {
            showMessage("File not found on device or no viewer available")
        }
    }

    fun shareDownloadedFile(activityContext: Context, item: com.fevro.browser.data.DownloadEntity) {
        val shared = downloadEngine.shareDownloadedFile(activityContext, item)
        if (!shared) {
            showMessage("File unavailable to share")
        }
    }

    // --- SwiftShield, Filter Lists & Custom Search Engines ---

    fun toggleProtectionForCurrentSite() {
        val host = _uiState.value.activeTab?.displayHost ?: return
        if (host == "Start Page" || host == "Incognito") return
        val currentlyProtected = shieldEngine.isSiteProtected(host)
        viewModelScope.launch {
            repository.setSiteAllowed(host, allowed = currentlyProtected)
            _uiState.value.activeTab?.id?.let { sessionManager.reload(it) }
            showMessage(if (currentlyProtected) "SwiftShield paused for $host" else "SwiftShield enabled for $host")
        }
    }

    fun addAllowlistedHost(rawDomain: String) {
        val normalized = SwiftShieldEngine.normalizeHost(rawDomain)
        if (!SwiftShieldEngine.isValidDomain(normalized)) {
            showMessage("Enter a valid domain (e.g. example.com)")
            return
        }
        viewModelScope.launch {
            repository.setSiteAllowed(normalized, allowed = true)
            val activeTab = _uiState.value.activeTab
            if (activeTab != null && !activeTab.isStartPage) {
                val activeHost = SwiftShieldEngine.normalizeHost(activeTab.url)
                if (activeHost == normalized || activeHost.endsWith(".$normalized")) {
                    sessionManager.reload(activeTab.id)
                }
            }
            showMessage("Whitelisted $normalized — ad blocking disabled")
        }
    }

    fun removeAllowlistedHost(host: String) {
        val normalized = SwiftShieldEngine.normalizeHost(host)
        viewModelScope.launch {
            repository.setSiteAllowed(normalized, allowed = false)
            val activeTab = _uiState.value.activeTab
            if (activeTab != null && !activeTab.isStartPage) {
                val activeHost = SwiftShieldEngine.normalizeHost(activeTab.url)
                if (activeHost == normalized || activeHost.endsWith(".$normalized")) {
                    sessionManager.reload(activeTab.id)
                }
            }
            showMessage("Re-enabled ad blocking for $normalized")
        }
    }

    fun clearAllAllowlistedHosts() {
        viewModelScope.launch {
            repository.clearAllowlistedHosts()
            showMessage("Cleared all whitelisted sites")
        }
    }

    fun clearDataForCurrentSite() {
        val host = _uiState.value.activeTab?.displayHost ?: return
        sessionManager.clearSiteDataForHost(host)
        showMessage("Cleared site data for $host")
    }

    fun toggleFilterSubscription(id: String, enabled: Boolean) {
        viewModelScope.launch { repository.toggleFilterSubscription(id, enabled) }
    }

    fun addCustomFilterSubscription(name: String, url: String) {
        if (url.isBlank()) return
        viewModelScope.launch {
            val created = repository.addCustomFilterSubscription(name, url)
            if (created == null) {
                showMessage("Enter a valid public https:// filter list URL")
                return@launch
            }
            showMessage("Filter list added — updating...")
            updateFilterListsNow(silent = false)
        }
    }

    fun deleteCustomFilterSubscription(id: String) {
        viewModelScope.launch { repository.deleteCustomFilterSubscription(id) }
    }

    fun addCustomBlockedDomain(domain: String) {
        viewModelScope.launch {
            repository.addCustomBlockedDomain(domain)
            showMessage("Added custom block rule")
        }
    }

    fun removeCustomBlockedDomain(domain: String) {
        viewModelScope.launch { repository.removeCustomBlockedDomain(domain) }
    }

    fun updateFilterListsNow(silent: Boolean = false) {
        if (_uiState.value.isUpdatingFilterLists) return
        viewModelScope.launch {
            _uiState.update { it.copy(isUpdatingFilterLists = true) }
            val prefs = _uiState.value.preferences
            val summary = repository.updateAllFilterLists(
                respectWifiOnly = silent,
                wifiOnlyEnabled = prefs.filterUpdateWifiOnly
            )
            _uiState.update {
                it.copy(
                    isUpdatingFilterLists = false,
                    activeRuleCount = shieldEngine.activeRuleCount()
                )
            }
            if (!silent) {
                val msg = if (summary.updatedSubscriptions > 0) {
                    "Updated ${summary.updatedSubscriptions} lists (${summary.totalRulesLoaded} rules)"
                } else {
                    "Filter lists offline — using ${shieldEngine.activeRuleCount()} built-in rules"
                }
                showMessage(msg)
            }
        }
    }

    fun selectDefaultSearchEngine(engineId: String) {
        updatePreferences { it.copy(defaultSearchEngineId = engineId) }
    }

    fun addCustomSearchEngine(name: String, templateUrl: String) {
        if (name.isBlank() || templateUrl.isBlank()) return
        viewModelScope.launch {
            val engine = repository.addCustomSearchEngine(name, templateUrl)
            if (engine == null) {
                showMessage("Enter a valid https:// search engine URL")
                return@launch
            }
            updatePreferences { it.copy(defaultSearchEngineId = engine.id) }
            showMessage("Added ${engine.name} search engine")
        }
    }

    fun deleteCustomSearchEngine(id: String) {
        viewModelScope.launch {
            repository.deleteCustomSearchEngine(id)
            if (_uiState.value.preferences.defaultSearchEngineId == id) {
                updatePreferences { it.copy(defaultSearchEngineId = "google") }
            }
        }
    }

    // --- Overlays, Sheets & Preferences ---

    fun setOverlay(overlay: ActiveOverlay) {
        if (overlay != ActiveOverlay.READER_VIEW) {
            readerTtsController.stopAndHide()
        }
        _uiState.update {
            it.copy(
                activeOverlay = overlay,
                activeSheet = ActiveBottomSheet.NONE,
                tabSearchQuery = if (overlay != ActiveOverlay.TAB_SWITCHER) "" else it.tabSearchQuery,
                isChromeVisible = true
            )
        }
    }

    fun openLibrary(tab: LibraryTab = LibraryTab.BOOKMARKS) {
        analyticsTracker.recordFeatureUsed("library_${tab.name.lowercase()}", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.LIBRARY,
                activeSheet = ActiveBottomSheet.NONE,
                activeLibraryTab = tab
            )
        }
    }

    fun openDownloads() {
        analyticsTracker.recordFeatureUsed("downloads_manager", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.DOWNLOADS,
                activeSheet = ActiveBottomSheet.NONE,
                isChromeVisible = true
            )
        }
    }

    fun openCustomization(section: CustomizationSection = CustomizationSection.THEME) {
        analyticsTracker.recordFeatureUsed("customization", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.CUSTOMIZATION,
                activeSheet = ActiveBottomSheet.NONE,
                activeCustomizationSection = section,
                isChromeVisible = true
            )
        }
    }

    fun setCustomizationSection(section: CustomizationSection) {
        _uiState.update { it.copy(activeCustomizationSection = section) }
    }

    fun openSettings(section: SettingsSection = SettingsSection.GENERAL) {
        analyticsTracker.recordFeatureUsed("settings", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.SETTINGS,
                activeSheet = ActiveBottomSheet.NONE,
                activeSettingsSection = section,
                isChromeVisible = true
            )
        }
    }

    fun setSettingsSection(section: SettingsSection) {
        _uiState.update { it.copy(activeSettingsSection = section) }
    }

    fun setLibraryTab(tab: LibraryTab) {
        _uiState.update { it.copy(activeLibraryTab = tab) }
    }

    fun resetAllSettingsToDefaults() {
        viewModelScope.launch {
            repository.preferencesStore.resetToDefaults()
            showMessage("All settings reset to defaults")
        }
    }

    fun resetAllSitePermissions() {
        viewModelScope.launch(Dispatchers.IO) {
            repository.clearAllSitePermissions()
            showMessage("Cleared all per-site permission overrides")
        }
    }

    fun clearCacheOnly() {
        sessionManager.clearAllBrowserCacheAndCookies(clearCookies = false)
        showMessage("Web cache cleared")
    }

    fun setBottomSheet(sheet: ActiveBottomSheet) {
        if (sheet == ActiveBottomSheet.SHIELD_PANEL) {
            val isIncognito = _uiState.value.activeTab?.isIncognito == true
            analyticsTracker.recordFeatureUsed("shield_panel", isIncognito = isIncognito)
        }
        _uiState.update { it.copy(activeSheet = sheet, isChromeVisible = true) }
    }

    // --- Local Encrypted Password Manager & Quick Feedback ---

    fun openPasswordVault() {
        analyticsTracker.recordFeatureUsed("password_manager", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.PASSWORDS,
                activeSheet = ActiveBottomSheet.NONE,
                isChromeVisible = true
            )
        }
    }

    fun attachActivity(activity: Activity) {
        sessionManager.attachActivity(activity)
    }

    fun detachActivity(activity: Activity) {
        sessionManager.detachActivity(activity)
    }

    fun openAdBlocker() {
        val isIncognito = _uiState.value.activeTab?.isIncognito == true
        analyticsTracker.recordFeatureUsed("ad_blocker", isIncognito = isIncognito)
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.AD_BLOCKER,
                activeSheet = ActiveBottomSheet.NONE,
                isChromeVisible = true
            )
        }
    }

    fun openSiteTrackerInspector() {
        val isIncognito = _uiState.value.activeTab?.isIncognito == true
        analyticsTracker.recordFeatureUsed("site_tracker_inspector", isIncognito = isIncognito)
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.SITE_TRACKER_INSPECTOR,
                activeSheet = ActiveBottomSheet.NONE,
                isChromeVisible = true
            )
        }
    }

    fun setSiteTrackerException(siteHost: String, trackerHost: String, allowTracker: Boolean) {
        viewModelScope.launch {
            repository.setSiteTrackerException(siteHost, trackerHost, allowTracker)
            showMessage(
                if (allowTracker) "Allowed $trackerHost on $siteHost (reload to apply)"
                else "Blocked $trackerHost on $siteHost (reload to apply)"
            )
        }
    }

    fun removeSiteTrackerException(siteHost: String, trackerHost: String) {
        viewModelScope.launch {
            repository.removeSiteTrackerException(siteHost, trackerHost)
            showMessage("Reset rule for $trackerHost on $siteHost")
        }
    }

    fun deleteSiteTrackerStats(siteHost: String) {
        viewModelScope.launch {
            repository.deleteSiteTrackerStats(siteHost)
            showMessage("Removed tracker history for $siteHost")
        }
    }

    fun clearAllSiteTrackerStats() {
        viewModelScope.launch {
            repository.clearAllSiteTrackerStats()
            showMessage("Cleared all site tracker history")
        }
    }

    fun clearAllSiteTrackerExceptions() {
        viewModelScope.launch {
            repository.clearAllSiteTrackerExceptions()
            showMessage("Reset all per-site tracker rules")
        }
    }

    fun openFeedbackSheet() {
        _uiState.update {
            it.copy(
                activeSheet = ActiveBottomSheet.FEEDBACK,
                feedbackErrorMessage = null,
                isChromeVisible = true
            )
        }
    }

    fun clearFeedbackError() {
        _uiState.update { it.copy(feedbackErrorMessage = null) }
    }

    fun submitFeedback(rating: Int, category: String, message: String) {
        if (_uiState.value.isSubmittingFeedback) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingFeedback = true, feedbackErrorMessage = null) }
            val result = firebaseFeedbackRepository.submitFeedback(
                rating = rating,
                category = category,
                message = message,
                appVersion = BuildConfig.VERSION_NAME
            )
            result.fold(
                onSuccess = {
                    feedbackStore.submit(rating, category, message)
                    _uiState.update {
                        it.copy(
                            isSubmittingFeedback = false,
                            feedbackErrorMessage = null,
                            activeSheet = ActiveBottomSheet.NONE
                        )
                    }
                    showMessage("Feedback sent! Thank you for helping improve Fevro.")
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isSubmittingFeedback = false,
                            feedbackErrorMessage = error.localizedMessage
                                ?: "Could not send feedback. Check your internet connection and try again."
                        )
                    }
                }
            )
        }
    }

    // --- Crash Reporting & Diagnostics ---

    fun openCrashReports() {
        analyticsTracker.recordFeatureUsed("crash_reports", isIncognito = _uiState.value.activeTab?.isIncognito == true)
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.CRASH_REPORTS,
                activeSheet = ActiveBottomSheet.NONE,
                isChromeVisible = true
            )
        }
    }

    fun sendCrashReport(reportId: String, userNote: String = "") {
        val report = _uiState.value.crashReports.firstOrNull { it.id == reportId } ?: return
        if (report.id in _uiState.value.sendingCrashReportIds) return
        viewModelScope.launch {
            _uiState.update { it.copy(sendingCrashReportIds = it.sendingCrashReportIds + reportId) }
            val result = firebaseCrashReportRepository.submitCrashReport(
                report = report,
                userNoteOverride = userNote.takeIf { it.isNotBlank() }
            )
            result.fold(
                onSuccess = {
                    CrashReportManager.markUploaded(reportId, userNote.takeIf { it.isNotBlank() })
                    _uiState.update { it.copy(sendingCrashReportIds = it.sendingCrashReportIds - reportId) }
                    showMessage("Crash report sent. Thank you for helping improve Fevro.")
                },
                onFailure = { error ->
                    _uiState.update { it.copy(sendingCrashReportIds = it.sendingCrashReportIds - reportId) }
                    showMessage(
                        error.localizedMessage
                            ?: "Could not send crash report. You can still copy or share it locally."
                    )
                }
            )
        }
    }

    fun sendAllPendingCrashReports() {
        val pending = _uiState.value.crashReports.filter { !it.uploaded }
        if (pending.isEmpty()) {
            showMessage("All crash reports are already sent")
            return
        }
        viewModelScope.launch {
            var sentCount = 0
            for (report in pending) {
                if (report.id in _uiState.value.sendingCrashReportIds) continue
                _uiState.update { it.copy(sendingCrashReportIds = it.sendingCrashReportIds + report.id) }
                val res = firebaseCrashReportRepository.submitCrashReport(
                    report = report,
                    bypassCooldown = true
                )
                if (res.isSuccess) {
                    CrashReportManager.markUploaded(report.id)
                    sentCount++
                }
                _uiState.update { it.copy(sendingCrashReportIds = it.sendingCrashReportIds - report.id) }
            }
            if (sentCount > 0) {
                showMessage("Sent $sentCount crash report${if (sentCount == 1) "" else "s"}")
            } else {
                showMessage("Could not send crash reports. Check your connection and try again.")
            }
        }
    }

    private fun autoSendPendingCrashReports() {
        val pending = CrashReportManager.reportsFlow.value.filter {
            !it.uploaded && (it.kind == CrashReportKind.APP_CRASH || it.kind == CrashReportKind.RENDERER_CRASH || it.kind == CrashReportKind.ANR)
        }
        if (pending.isEmpty()) return
        viewModelScope.launch {
            for (report in pending) {
                if (report.id in _uiState.value.sendingCrashReportIds) continue
                _uiState.update { it.copy(sendingCrashReportIds = it.sendingCrashReportIds + report.id) }
                val res = firebaseCrashReportRepository.submitCrashReport(
                    report = report,
                    bypassCooldown = true
                )
                if (res.isSuccess) {
                    CrashReportManager.markUploaded(report.id)
                }
                _uiState.update { it.copy(sendingCrashReportIds = it.sendingCrashReportIds - report.id) }
            }
        }
    }

    fun resolveCrashRecoveryPrompt(
        sendReport: Boolean,
        userNote: String = "",
        openDetails: Boolean = false,
        enableAutoSend: Boolean = false
    ) {
        val pending = _uiState.value.pendingCrashRecoveryReport ?: return
        CrashReportManager.acknowledgeReport(pending.id)
        if (sendReport && enableAutoSend) {
            updatePreferences { it.copy(autoSendCrashReports = true) }
        }
        if (sendReport) {
            sendCrashReport(pending.id, userNote)
        }
        if (openDetails) {
            openCrashReports()
        }
    }

    fun openActiveTabOverHttpFallback() {
        val tab = _uiState.value.activeTab ?: return
        if (tab.isStartPage) return
        val httpUrl = sessionManager.loadUrlOverHttpFallback(
            tabId = tab.id,
            url = tab.url,
            isIncognito = tab.isIncognito,
            isDesktopMode = tab.isDesktopMode,
            textZoomPercent = tab.textZoomPercent
        ) ?: return
        updateTab(tab.id) {
            it.copy(
                url = httpUrl,
                hasError = false,
                errorDescription = "",
                errorCode = 0,
                isOfflineError = false,
                isSecurityBlocked = false,
                securityBlockTitle = "",
                canFallbackToHttp = false,
                isLoading = true,
                progress = 12
            )
        }
        showMessage("Opened over HTTP (Not secure) for this session")
    }

    fun createDiagnosticReport(note: String = "") {
        val state = _uiState.value
        CrashReportManager.recordDiagnosticSnapshot(
            context = getApplication(),
            openTabsCount = state.tabs.size,
            activeRuleCount = state.activeRuleCount,
            isOnline = state.isOnline,
            note = note
        )
        showMessage("Diagnostic snapshot recorded")
    }

    fun deleteCrashReport(reportId: String) {
        CrashReportManager.deleteReport(reportId)
        showMessage("Crash report deleted")
    }

    fun clearAllCrashReports() {
        CrashReportManager.clearAllReports()
        showMessage("Cleared all local crash reports")
    }

    fun formatCrashReportText(report: CrashReport): String {
        return CrashReportManager.formatAsShareableText(report)
    }

    fun writeShareableCrashReportFile(report: CrashReport): java.io.File? {
        return CrashReportManager.writeShareableReportFile(getApplication(), report)
    }

    fun savePendingCredential(username: String, password: String) {
        val state = _uiState.value
        val pending = state.pendingCredentialPrompt ?: return
        if (state.activeTab?.isIncognito == true || !state.preferences.passwordManagerEnabled) {
            dismissSavePasswordPrompt()
            return
        }
        // Preserve leading/trailing whitespace — passwords may intentionally include spaces.
        if (password.isEmpty() || password.length > EncryptedPasswordStore.MAX_PASSWORD_LENGTH) return
        val saved = passwordStore.upsertCredential(
            hostOrUrl = pending.host,
            originUrl = pending.originUrl,
            username = username.trim(),
            password = password
        )
        if (saved == null) {
            showMessage(_uiState.value.passwordVaultError ?: "Password Manager is unavailable")
            return
        }
        analyticsTracker.recordPasswordSaved(isIncognito = _uiState.value.activeTab?.isIncognito == true)
        _uiState.update {
            it.copy(
                pendingCredentialPrompt = null,
                activeSheet = ActiveBottomSheet.NONE,
                autofillMatchesForActiveTab = emptyList(),
                autofillBannerDismissedForHost = it.activeTab?.displayHost?.takeIf { h -> h.isNotBlank() } ?: pending.host
            )
        }
        showMessage(if (pending.isUpdate) "Updated password for ${pending.host}" else "Saved encrypted password for ${pending.host}")
    }

    fun neverSaveForPendingHost() {
        val pending = _uiState.value.pendingCredentialPrompt ?: return
        if (!passwordStore.addNeverSaveHost(pending.host)) {
            showMessage(_uiState.value.passwordVaultError ?: "Password Manager is unavailable")
            return
        }
        _uiState.update {
            it.copy(
                pendingCredentialPrompt = null,
                activeSheet = ActiveBottomSheet.NONE
            )
        }
        showMessage("Won't ask to save passwords for ${pending.host}")
    }

    fun dismissSavePasswordPrompt() {
        _uiState.update {
            it.copy(
                pendingCredentialPrompt = null,
                activeSheet = if (it.activeSheet == ActiveBottomSheet.SAVE_PASSWORD) ActiveBottomSheet.NONE else it.activeSheet
            )
        }
    }

    fun autofillActiveTab(credential: SavedCredential) {
        val state = _uiState.value
        if (!state.preferences.passwordManagerEnabled) {
            showMessage("Password Manager is turned off in settings")
            return
        }
        val tab = state.activeTab ?: return
        if (tab.isStartPage || tab.isIncognito || !tab.url.startsWith("https://", true)) {
            showMessage("Auto-fill is only allowed on secure HTTPS pages")
            return
        }
        val savedOriginOrHost = credential.originUrl.ifBlank { credential.host }
        if (!EncryptedPasswordStore.isEquivalentOriginForAutofill(savedOriginOrHost, tab.url)) {
            showMessage("Saved login does not match the current site origin")
            return
        }
        sessionManager.autofillCredentials(
            tabId = tab.id,
            expectedOriginUrl = tab.url,
            username = credential.username,
            password = credential.password
        ) { filled ->
            if (filled) {
                analyticsTracker.recordPasswordAutofilled(isIncognito = tab.isIncognito)
                showMessage("Auto-filled ${credential.username.ifBlank { credential.host }}")
            } else {
                showMessage("Open a login form on ${tab.displayHost} to auto-fill")
            }
        }
        _uiState.update { it.copy(autofillBannerDismissedForHost = tab.displayHost) }
    }

    fun dismissAutofillBanner() {
        val host = _uiState.value.activeTab?.displayHost ?: return
        _uiState.update {
            it.copy(
                autofillBannerDismissedForHost = host,
                autofillMatchesForActiveTab = emptyList()
            )
        }
    }

    fun saveManualCredential(hostOrUrl: String, username: String, password: String, existingId: String? = null) {
        val rawInput = hostOrUrl.trim()
        val normHost = EncryptedPasswordStore.normalizeExactHost(rawInput)
        val resolvedOrigin = if (rawInput.contains("://")) rawInput else "https://$normHost"
        if (normHost.isBlank() || !EncryptedPasswordStore.isSafeOriginUrl(resolvedOrigin)) {
            showMessage("Enter a valid website address (http or https)")
            return
        }
        if (password.isEmpty() || password.length > EncryptedPasswordStore.MAX_PASSWORD_LENGTH) {
            showMessage("Password must be between 1 and ${EncryptedPasswordStore.MAX_PASSWORD_LENGTH} characters")
            return
        }
        val saved = passwordStore.upsertCredential(
            hostOrUrl = normHost,
            originUrl = resolvedOrigin,
            username = username.trim(),
            password = password,
            existingId = existingId
        )
        if (saved == null) {
            showMessage(_uiState.value.passwordVaultError ?: "Password Manager is unavailable")
            return
        }
        analyticsTracker.recordPasswordSaved(isIncognito = _uiState.value.activeTab?.isIncognito == true)
        showMessage(if (existingId != null) "Updated login for $normHost" else "Saved encrypted login for $normHost")
    }

    fun deleteCredential(id: String) {
        if (passwordStore.deleteCredential(id)) {
            showMessage("Deleted saved password")
        } else {
            showMessage(_uiState.value.passwordVaultError ?: "Password Manager is unavailable")
        }
    }

    fun removeNeverSavePasswordHost(host: String) {
        if (!passwordStore.removeNeverSaveHost(host)) {
            showMessage(_uiState.value.passwordVaultError ?: "Password Manager is unavailable")
        }
    }

    fun clearAllSavedCredentials() {
        if (passwordStore.clearAllCredentials()) {
            showMessage("Cleared all saved passwords")
        } else {
            showMessage(_uiState.value.passwordVaultError ?: "Password Manager is unavailable")
        }
    }

    // --- Import / Export (Bookmarks HTML & Passwords CSV) ---

    fun exportBookmarksToHtml(): String {
        return ImportExportHelper.exportBookmarksHtml(_uiState.value.bookmarks)
    }

    fun importBookmarksFromHtml(html: String) {
        val parsed = ImportExportHelper.parseBookmarksHtml(html)
        if (parsed.isEmpty()) {
            showMessage("No valid bookmarks found in selected file")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val existingUrls = _uiState.value.bookmarks.map { it.url.lowercase() }.toHashSet()
            var addedCount = 0
            parsed.forEach { item ->
                if (existingUrls.add(item.url.lowercase())) {
                    repository.upsertBookmark(
                        title = item.title,
                        url = item.url,
                        folder = item.folder,
                        isSpeedDial = false
                    )
                    addedCount++
                }
            }
            val msg = if (addedCount > 0) {
                "Imported $addedCount bookmark${if (addedCount == 1) "" else "s"}"
            } else {
                "All ${parsed.size} bookmarks were already saved"
            }
            showMessage(msg)
        }
    }

    fun exportPasswordsToCsv(): String {
        return ImportExportHelper.exportPasswordsCsv(_uiState.value.savedCredentials)
    }

    fun importPasswordsFromCsv(csv: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val parsed = ImportExportHelper.parsePasswordsCsv(csv)
            if (parsed.isEmpty()) {
                showMessage("No valid Chrome/Firefox password entries found in CSV")
                return@launch
            }
            var importedCount = 0
            parsed.forEach { item ->
                val saved = passwordStore.upsertCredential(
                    hostOrUrl = item.host,
                    originUrl = item.originUrl,
                    username = item.username,
                    password = item.password
                )
                if (saved != null) importedCount++
            }
            if (importedCount > 0) {
                showMessage("Imported $importedCount password${if (importedCount == 1) "" else "s"} into Password Manager")
            } else {
                showMessage(_uiState.value.passwordVaultError ?: "Could not import passwords into Password Manager")
            }
        }
    }

    // --- First-Run Privacy Consent, Onboarding, Media Quick Controls, & Text Selection Share ---

    private fun requiresPrivacyConsentPopup(): Boolean {
        return com.fevro.browser.BuildConfig.APPGALLERY_EDITION ||
            com.fevro.browser.BuildConfig.CHINA_MAINLAND_EDITION
    }

    private fun isAnalyticsAllowedNow(
        prefsAccepted: Boolean = _uiState.value.preferences.hasAcceptedPrivacyPolicy ||
            com.fevro.browser.ui.components.PrivacyConsentStore.isAccepted(getApplication())
    ): Boolean {
        if (!com.fevro.browser.BuildConfig.FIREBASE_ANALYTICS_ENABLED) return false
        if (com.fevro.browser.data.RegionDetector.isChinaMainland) return false
        if (!requiresPrivacyConsentPopup()) return true
        return prefsAccepted
    }

    fun acceptPrivacyPolicy() {
        com.fevro.browser.ui.components.PrivacyConsentStore.markAccepted(getApplication())
        val isChina = com.fevro.browser.data.RegionDetector.isChinaMainland
        analyticsTracker.setAnalyticsCollectionEnabled(!isChina)
        if (!isChina) {
            runCatching { analyticsTracker.recordAppOpen() }
            if (com.fevro.browser.data.RegionDetector.isAutoDetectionEnabled) {
                runChinaNetworkFallbackProbeIfNeeded()
            }
        }
        updatePreferences { it.copy(hasAcceptedPrivacyPolicy = true) }
    }

    private fun runChinaNetworkFallbackProbeIfNeeded() {
        if (!com.fevro.browser.data.RegionDetector.isAutoDetectionEnabled) return
        viewModelScope.launch {
            val detectedChinaNetwork = runCatching {
                com.fevro.browser.data.RegionDetector.probeNetworkRegionIfNeeded(getApplication())
            }.getOrDefault(false)
            if (detectedChinaNetwork) {
                analyticsTracker.setAnalyticsCollectionEnabled(false)
                runCatching { repository.ensureSeeded() }
                updatePreferences { prefs ->
                    val nextEngine = if (prefs.defaultSearchEngineId == "google" ||
                        prefs.defaultSearchEngineId == "duckduckgo"
                    ) {
                        "baidu"
                    } else {
                        prefs.defaultSearchEngineId
                    }
                    prefs.copy(
                        defaultSearchEngineId = nextEngine,
                        startPageShowNews = false,
                        secureDnsProvider = SecureDnsProvider.SYSTEM
                    )
                }
            }
        }
    }

    fun completeOnboarding() {
        analyticsTracker.recordOnboardingEvent("completed")
        updatePreferences { it.copy(hasCompletedOnboarding = true) }
        sessionManager.prewarm()
    }

    fun skipOnboarding() {
        analyticsTracker.recordOnboardingEvent("skipped")
        updatePreferences { it.copy(hasCompletedOnboarding = true) }
        sessionManager.prewarm()
    }

    fun replayOnboarding() {
        _uiState.update {
            it.copy(
                activeOverlay = ActiveOverlay.NONE,
                activeSheet = ActiveBottomSheet.NONE
            )
        }
        updatePreferences { it.copy(hasCompletedOnboarding = false) }
    }

    fun toggleBackgroundAudio() {
        val next = !_uiState.value.preferences.backgroundAudioEnabled
        updatePreferences { it.copy(backgroundAudioEnabled = next) }
        sessionManager.syncBackgroundAudioEnabled(next)
        val media = BrowserMediaHub.currentState
        if (media.source == BrowserMediaSource.WEB_MEDIA && media.tabId.isNotBlank()) {
            if (!next) {
                BrowserMediaHub.dismissNotification(getApplication(), BrowserMediaSource.WEB_MEDIA)
            } else if (media.isPlaying) {
                BrowserMediaHub.updateMedia(
                    context = getApplication(),
                    source = BrowserMediaSource.WEB_MEDIA,
                    tabId = media.tabId,
                    title = media.title,
                    subtitle = media.subtitle,
                    isPlaying = true,
                    supportsSkip = media.supportsSkip,
                    isIncognito = media.isIncognito,
                    showNotification = true
                )
            }
        }
        showMessage(if (next) "Background audio enabled" else "Background audio off")
    }

    fun dismissMediaPillForActiveTab() {
        val activeId = _uiState.value.activeTabId
        _uiState.update { it.copy(dismissedMediaPillTabId = activeId) }
    }

    fun consumePendingShareText() {
        _uiState.update { it.copy(pendingShareText = null) }
    }

    fun retryUnlockPasswordVault() {
        if (passwordStore.retryUnlock()) {
            showMessage("Password Manager unlocked")
        } else {
            showMessage(_uiState.value.passwordVaultError ?: "Secure storage is still unavailable")
        }
    }

    fun resetCorruptedPasswordVault() {
        if (passwordStore.resetCorruptedVault()) {
            showMessage("Password Manager reset and ready")
        } else {
            showMessage("Could not re-initialize encrypted storage on this device")
        }
    }

    fun updatePreferences(transform: (BrowserPreferencesState) -> BrowserPreferencesState) {
        viewModelScope.launch {
            repository.preferencesStore.update(transform)
        }
    }

    fun showMessage(message: String) {
        _uiState.update {
            it.copy(
                snackbarMessage = message,
                canUndoClosedTabs = false,
                canUndoDismissedMostVisited = false
            )
        }
    }

    fun clearSnackbar() {
        _uiState.update {
            it.copy(
                snackbarMessage = null,
                canUndoClosedTabs = false,
                canUndoDismissedMostVisited = false
            )
        }
    }

    fun getWebViewForTab(tab: TabSession): WebView {
        return sessionManager.getOrCreateWebView(
            tabId = tab.id,
            isIncognito = tab.isIncognito,
            isDesktopMode = tab.isDesktopMode,
            textZoomPercent = tab.textZoomPercent
        )
    }

    fun dismissFullscreenVideo() {
        _fullscreenCustomView.value?.second?.onCustomViewHidden()
        _fullscreenCustomView.value = null
    }

    fun handleClearOnExitIfNeeded() {
        val prefs = _uiState.value.preferences
        if (_uiState.value.tabs.any { it.isIncognito }) {
            sessionManager.purgeIncognitoSessionData()
            downloadEngine.purgeIncognitoDownloads()
        }
        if (prefs.clearHistoryOnExit) {
            exitCleanupScope.launch {
                runCatching { repository.clearAllHistory() }
                runCatching { repository.clearSearchHistory() }
                runCatching { repository.clearAllSiteTrackerStats() }
            }
        }
        if (prefs.clearCacheOnExit || prefs.clearCookiesOnExit) {
            sessionManager.clearAllBrowserCacheAndCookies(clearCookies = prefs.clearCookiesOnExit)
        }
    }

    private fun captureActiveTabThumbnail() {
        val active = _uiState.value.activeTab ?: return
        if (active.isStartPage || active.isIncognito) return
        val bmp = sessionManager.captureThumbnail(active.id) ?: return
        updateTab(active.id) { it.copy(thumbnail = bmp) }
    }

    private fun updateTab(tabId: String, transform: (TabSession) -> TabSession) {
        _uiState.update { state ->
            state.copy(tabs = state.tabs.map { if (it.id == tabId) transform(it) else it })
        }
    }

    // --- WebViewSessionListener Callbacks ---

    override fun onPageStarted(tabId: String, url: String) {
        clearMediaStateForTab(tabId)
        if (_uiState.value.elementZapper.isActive && _uiState.value.elementZapper.tabId == tabId) {
            _uiState.update { it.copy(elementZapper = ElementZapperState()) }
        }
        if (_uiState.value.autoScroll.isActive && _uiState.value.autoScroll.tabId == tabId) {
            _uiState.update { it.copy(autoScroll = AutoScrollState()) }
        }
        if (_uiState.value.activeTabId == tabId && !_uiState.value.isViewportAtTop) {
            _uiState.update { it.copy(isViewportAtTop = true) }
        }
        synchronized(pendingTabBlockedIncrements) {
            pendingTabBlockedIncrements.remove(tabId)
            pendingTabBlockedHosts.remove(tabId)
            pendingTabTrackerEvents.remove(tabId)
        }
        val prevTabUrl = _uiState.value.tabs.firstOrNull { it.id == tabId }?.url
        if (prevTabUrl != url) {
            synchronized(pendingNetworkLogsByTab) { pendingNetworkLogsByTab.remove(tabId) }
            val prevHost = prevTabUrl?.let { SwiftShieldEngine.normalizeHost(it) }.orEmpty()
            val newHost = SwiftShieldEngine.normalizeHost(url)
            val hostChanged = prevHost.isNotBlank() && newHost.isNotBlank() && !prevHost.equals(newHost, ignoreCase = true)
            _uiState.update { state ->
                state.copy(
                    devNetworkEntriesByTab = state.devNetworkEntriesByTab - tabId,
                    autofillMatchesForActiveTab = if (state.activeTabId == tabId) emptyList() else state.autofillMatchesForActiveTab,
                    autofillBannerDismissedForHost = if (state.activeTabId == tabId && hostChanged) null else state.autofillBannerDismissedForHost
                )
            }
        }
        updateTab(tabId) {
            val isSameUrl = it.url == url
            it.copy(
                url = url,
                isLoading = true,
                progress = 15,
                mediaPlaybackRate = if (isSameUrl) it.mediaPlaybackRate else 1.0f,
                blockedCount = if (isSameUrl) it.blockedCount else 0,
                blockedHosts = if (isSameUrl) it.blockedHosts else emptyMap(),
                trackerRecords = if (isSameUrl) it.trackerRecords else emptyMap(),
                recentTrackerLog = if (isSameUrl) it.recentTrackerLog else emptyList(),
                popupsBlockedCount = if (isSameUrl) it.popupsBlockedCount else 0,
                hasError = false,
                errorDescription = "",
                errorCode = 0,
                isOfflineError = false,
                isSecurityBlocked = false,
                securityBlockTitle = "",
                isReaderEligible = false
            )
        }
    }

    override fun onPageFinished(
        tabId: String,
        url: String,
        title: String,
        loadTimeMs: Long?,
        canGoBack: Boolean,
        canGoForward: Boolean
    ) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        updateTab(tabId) {
            it.copy(
                url = url,
                title = title,
                isLoading = false,
                progress = 100,
                loadTimeMs = loadTimeMs ?: it.loadTimeMs,
                canGoBack = canGoBack,
                canGoForward = canGoForward,
                lastActiveAt = System.currentTimeMillis()
            )
        }
        if (tab != null && !tab.isIncognito && url.startsWith("http")) {
            val normalizedVisitUrl = url.substringBefore('#')
            val previousUrl = lastAnalyticsUrlByTab[tabId]
            if (previousUrl != normalizedVisitUrl) {
                lastAnalyticsUrlByTab[tabId] = normalizedVisitUrl
                analyticsTracker.recordPageVisit(isIncognito = false)
            }
            viewModelScope.launch { repository.recordHistory(title, url) }
        }
        if (_uiState.value.activeTabId == tabId) {
            _uiState.update { state ->
                val keepMatches = if (url.startsWith("https://", ignoreCase = true)) {
                    state.autofillMatchesForActiveTab.filter { cred ->
                        EncryptedPasswordStore.isEquivalentOriginForAutofill(
                            cred.originUrl.ifBlank { cred.host },
                            url
                        )
                    }
                } else {
                    emptyList()
                }
                state.copy(autofillMatchesForActiveTab = keepMatches)
            }
        }
    }

    override fun onTextSelectionAction(action: WebTextSelectionAction, selectedText: String) {
        val trimmed = selectedText.trim()
        if (trimmed.isEmpty()) return
        val state = _uiState.value
        val activeTab = state.activeTab
        val isIncognito = activeTab?.isIncognito == true
        when (action) {
            WebTextSelectionAction.SEARCH -> {
                val searchUrl = state.activeSearchEngine.buildQueryUrl(trimmed)
                createNewTab(
                    url = searchUrl,
                    isIncognito = isIncognito,
                    switchToTab = true,
                    parentTabId = activeTab?.id
                )
            }
            WebTextSelectionAction.TRANSLATE -> {
                val selectedLang = AppLanguage.fromTag(state.preferences.appLanguageTag)
                val targetCode = AppLanguage.translateTargetCode(selectedLang)
                val translateUrl = if (com.fevro.browser.data.RegionDetector.isChinaMainland) {
                    "https://cn.bing.com/translator/?text=${Uri.encode(trimmed)}"
                } else {
                    "https://translate.google.com/?sl=auto&tl=$targetCode&text=${Uri.encode(trimmed)}&op=translate"
                }
                createNewTab(
                    url = translateUrl,
                    isIncognito = isIncognito,
                    switchToTab = true,
                    parentTabId = activeTab?.id
                )
            }
            WebTextSelectionAction.SHARE -> {
                _uiState.update { it.copy(pendingShareText = trimmed) }
            }
            WebTextSelectionAction.OPEN_IN_NEW_TAB -> {
                val targetUrl = if (OmniboxSuggestionRanker.looksLikeUrl(trimmed)) {
                    if (trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)) {
                        trimmed
                    } else {
                        "https://$trimmed"
                    }
                } else {
                    state.activeSearchEngine.buildQueryUrl(trimmed)
                }
                createNewTab(
                    url = targetUrl,
                    isIncognito = isIncognito,
                    switchToTab = !state.preferences.openLinksInBackground,
                    parentTabId = activeTab?.id
                )
                if (state.preferences.openLinksInBackground) {
                    showMessage("Opened in background tab")
                }
            }
            WebTextSelectionAction.CLIP_TO_NOTES -> {
                addQuoteToSiteNotes(
                    host = activeTab?.displayHost,
                    quote = trimmed,
                    sourceUrl = activeTab?.url.orEmpty()
                )
            }
        }
    }

    override fun onSiteDisplayOverrideApplied(
        tabId: String,
        host: String,
        isDesktopMode: Boolean,
        textZoomPercent: Int
    ) {
        updateTab(tabId) { tab ->
            if (tab.isDesktopMode == isDesktopMode && tab.textZoomPercent == textZoomPercent) {
                tab
            } else {
                tab.copy(isDesktopMode = isDesktopMode, textZoomPercent = textZoomPercent)
            }
        }
    }

    override fun onProgressChanged(tabId: String, progress: Int) {
        val clamped = progress.coerceIn(0, 100)
        val current = _uiState.value.tabs.firstOrNull { it.id == tabId } ?: return
        val nextLoading = clamped < 100
        if (current.progress == clamped && current.isLoading == nextLoading) return
        // Coalesce tiny intermediate WebView progress ticks to avoid unnecessary Compose recompositions
        if (clamped in 15..95 && current.isLoading == nextLoading && kotlin.math.abs(clamped - current.progress) < 4) {
            return
        }
        updateTab(tabId) { it.copy(progress = clamped, isLoading = nextLoading) }
    }

    override fun onTitleChanged(tabId: String, title: String) {
        val current = _uiState.value.tabs.firstOrNull { it.id == tabId }
        if (current?.title == title) return
        updateTab(tabId) { it.copy(title = title) }
    }

    private fun isTabIncognito(tabId: String): Boolean {
        return _uiState.value.tabs.firstOrNull { it.id == tabId }?.isIncognito == true
    }

    override fun onTrackerBlocked(tabId: String, url: String) {
        val host = if (url.startsWith("shield://", ignoreCase = true)) {
            url.removePrefix("shield://").ifBlank { "cosmetic-filter" }
        } else {
            SwiftShieldEngine.normalizeHost(url).ifBlank { "tracker" }
        }
        val attr = TrackerDirectory.attribute(host, TrackerCategory.ANALYTICS)
        val pageHost = _uiState.value.tabs.firstOrNull { it.id == tabId }?.let {
            SwiftShieldEngine.normalizeHost(it.url)
        }.orEmpty()
        onTrackerEvent(
            tabId = tabId,
            pageHost = pageHost,
            requestUrl = url,
            decision = TrackerBlockDecision(
                blocked = true,
                isKnownTrackerOrAd = true,
                trackerHost = host,
                company = attr.company,
                category = attr.category,
                reason = "Blocked by shield"
            )
        )
    }

    override fun onTrackerEvent(
        tabId: String,
        pageHost: String,
        requestUrl: String,
        decision: TrackerBlockDecision
    ) {
        val hostLabel = decision.trackerHost.ifBlank { "tracker" }
        val isIncognito = isTabIncognito(tabId)
        // Coalesce high-frequency tracker bursts so Compose chrome doesn't recompose 50x/sec while loading
        synchronized(pendingTabBlockedIncrements) {
            if (decision.blocked) {
                pendingTabBlockedIncrements[tabId] = (pendingTabBlockedIncrements[tabId] ?: 0) + 1
                val hostsMap = pendingTabBlockedHosts.getOrPut(tabId) { linkedMapOf() }
                if (hostsMap.size < 40 || hostLabel in hostsMap) {
                    hostsMap[hostLabel] = (hostsMap[hostLabel] ?: 0) + 1
                }
            }
            val events = pendingTabTrackerEvents.getOrPut(tabId) { mutableListOf() }
            if (events.size < 120) {
                events.add(requestUrl to decision)
            }
            if (!isIncognito && decision.blocked && pageHost.isNotBlank() && !requestUrl.startsWith("shield://")) {
                val siteList = pendingSiteStatsDeltas.getOrPut(pageHost) { mutableListOf() }
                if (siteList.size < 200) {
                    siteList.add(decision)
                }
            }
        }
        if (tabBlockedUiFlushJob?.isActive != true) {
            tabBlockedUiFlushJob = viewModelScope.launch {
                delay(220)
                val (snapshot, hostSnapshot, eventSnapshot) = synchronized(pendingTabBlockedIncrements) {
                    val countCopy = pendingTabBlockedIncrements.toMap()
                    val hostsCopy = pendingTabBlockedHosts.mapValues { it.value.toMap() }
                    val eventsCopy = pendingTabTrackerEvents.mapValues { it.value.toList() }
                    pendingTabBlockedIncrements.clear()
                    pendingTabBlockedHosts.clear()
                    pendingTabTrackerEvents.clear()
                    Triple(countCopy, hostsCopy, eventsCopy)
                }
                if (snapshot.isNotEmpty() || eventSnapshot.isNotEmpty()) {
                    val now = System.currentTimeMillis()
                    _uiState.update { state ->
                        state.copy(
                            tabs = state.tabs.map { tab ->
                                val delta = snapshot[tab.id] ?: 0
                                val hostDeltas = hostSnapshot[tab.id].orEmpty()
                                val rawEvents = eventSnapshot[tab.id].orEmpty()
                                if (delta == 0 && rawEvents.isEmpty()) return@map tab

                                val mergedHosts = tab.blockedHosts.toMutableMap()
                                for ((host, count) in hostDeltas) {
                                    if (mergedHosts.size < 40 || host in mergedHosts) {
                                        mergedHosts[host] = (mergedHosts[host] ?: 0) + count
                                    }
                                }

                                val mergedRecords = tab.trackerRecords.toMutableMap()
                                val newLogs = ArrayList<TrackerLogEntry>(rawEvents.size)
                                for ((reqUrl, dec) in rawEvents) {
                                    val key = dec.trackerHost.ifBlank { "tracker" }
                                    val existing = mergedRecords[key]
                                    if (existing != null) {
                                        mergedRecords[key] = existing.copy(
                                            blockedHits = existing.blockedHits + if (dec.blocked) 1 else 0,
                                            allowedHits = existing.allowedHits + if (!dec.blocked) 1 else 0,
                                            reason = dec.reason,
                                            lastSeenAt = now
                                        )
                                    } else if (mergedRecords.size < 60) {
                                        mergedRecords[key] = SiteTrackerRecord(
                                            trackerHost = key,
                                            company = dec.company,
                                            category = dec.category,
                                            reason = dec.reason,
                                            blockedHits = if (dec.blocked) 1 else 0,
                                            allowedHits = if (!dec.blocked) 1 else 0,
                                            lastSeenAt = now
                                        )
                                    }
                                    newLogs.add(
                                        TrackerLogEntry(
                                            id = trackerLogSequence.getAndIncrement(),
                                            trackerHost = key,
                                            url = reqUrl.take(220),
                                            company = dec.company,
                                            category = dec.category,
                                            reason = dec.reason,
                                            wasBlocked = dec.blocked,
                                            timestamp = now
                                        )
                                    )
                                }
                                val combinedLogs = (newLogs.asReversed() + tab.recentTrackerLog).take(80)

                                tab.copy(
                                    blockedCount = tab.blockedCount + delta,
                                    blockedHosts = mergedHosts,
                                    trackerRecords = mergedRecords,
                                    recentTrackerLog = combinedLogs
                                )
                            }
                        )
                    }
                }
            }
        }
        if (decision.blocked && !isIncognito) {
            recordBlockedTelemetry(1L)
            if (siteTrackerDbFlushJob?.isActive != true) {
                siteTrackerDbFlushJob = viewModelScope.launch(Dispatchers.IO) {
                    delay(1200)
                    val batch = synchronized(pendingTabBlockedIncrements) {
                        val copy = pendingSiteStatsDeltas.mapValues { it.value.toList() }
                        pendingSiteStatsDeltas.clear()
                        copy
                    }
                    for ((siteHost, decisions) in batch) {
                        if (decisions.isEmpty()) continue
                        val catCounts = HashMap<TrackerCategory, Long>()
                        val companies = LinkedHashSet<String>()
                        val uniqueHosts = HashSet<String>()
                        for (d in decisions) {
                            catCounts[d.category] = (catCounts[d.category] ?: 0L) + 1L
                            if (d.company.isNotBlank() && d.company != "Page Script Filter") {
                                companies.add(d.company)
                            }
                            uniqueHosts.add(d.trackerHost)
                        }
                        runCatching {
                            repository.recordSiteTrackerBatch(
                                siteHost = siteHost,
                                blockedTotalDelta = decisions.size.toLong(),
                                categoryCounts = catCounts,
                                companiesSeen = companies,
                                uniqueTrackersOnPage = uniqueHosts.size
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onTrackingParamsStripped(tabId: String, count: Int) {
        if (count <= 0) return
        updateTab(tabId) { it.copy(strippedParamsCount = it.strippedParamsCount + count) }
        if (!isTabIncognito(tabId)) {
            recordBlockedTelemetry(count.toLong())
        }
    }

    override fun onPopupOrRedirectBlocked(tabId: String, url: String) {
        updateTab(tabId) {
            it.copy(
                popupsBlockedCount = it.popupsBlockedCount + 1,
                blockedCount = it.blockedCount + 1
            )
        }
        if (!isTabIncognito(tabId)) {
            recordBlockedTelemetry(1L)
        }
    }

    private fun recordBlockedTelemetry(increment: Long) {
        if (increment <= 0L) return
        synchronized(this) {
            pendingBlockedIncrements += increment
        }
        if (blockedFlushJob?.isActive != true) {
            blockedFlushJob = viewModelScope.launch {
                delay(1200)
                val delta = synchronized(this@BrowserViewModel) {
                    val d = pendingBlockedIncrements
                    pendingBlockedIncrements = 0L
                    d
                }
                if (delta > 0L) {
                    repository.preferencesStore.incrementTrackersBlocked(delta)
                    analyticsTracker.recordAdsBlocked(delta)
                }
            }
        }
    }

    override fun onPageError(tabId: String, description: String, errorCode: Int, failingUrl: String) {
        val connectivity = networkMonitor.refreshNow()
        val offlineError = NetworkConnectivityMonitor.isOfflinePageError(
            isDeviceOnline = connectivity.isOnline,
            errorCode = errorCode,
            description = description
        )
        _uiState.update {
            it.copy(
                isOnline = connectivity.isOnline,
                networkTransportLabel = connectivity.transportLabel
            )
        }
        val currentUrl = failingUrl.ifBlank {
            _uiState.value.tabs.firstOrNull { it.id == tabId }?.url.orEmpty()
        }
        val canHttpFallback = !offlineError && sessionManager.wasTabHttpsUpgraded(tabId, currentUrl)
        lastPageErrorElapsedMs = SystemClock.elapsedRealtime()
        analyticsTracker.recordSiteLoadError(
            errorCode = errorCode,
            description = description,
            isOffline = offlineError,
            canHttpFallback = canHttpFallback,
            isIncognito = isTabIncognito(tabId)
        )
        updateTab(tabId) {
            it.copy(
                isLoading = false,
                progress = 0,
                hasError = true,
                errorDescription = description,
                errorCode = errorCode,
                isOfflineError = offlineError,
                isSecurityBlocked = false,
                securityBlockTitle = "",
                canFallbackToHttp = !offlineError && sessionManager.wasTabHttpsUpgraded(tabId, failingUrl.ifBlank { it.url })
            )
        }
    }

    override fun onSslCertificateError(tabId: String, url: String, reason: String) {
        lastPageErrorElapsedMs = SystemClock.elapsedRealtime()
        analyticsTracker.recordSiteLoadError(
            errorCode = -11,
            description = "ssl $reason",
            isOffline = false,
            canHttpFallback = false,
            isIncognito = isTabIncognito(tabId)
        )
        updateTab(tabId) {
            it.copy(
                url = url.ifBlank { it.url },
                isLoading = false,
                progress = 0,
                hasError = true,
                isSecurityBlocked = true,
                isSafeBrowsingWarning = false,
                safeBrowsingThreatBadge = "",
                safeBrowsingUrl = "",
                securityBlockTitle = "Connection Not Private",
                errorDescription = "$reason Fevro Browser blocked this connection to protect your data."
            )
        }
    }

    override fun onSafeBrowsingThreat(tabId: String, threat: SafeBrowsingThreatInfo) {
        analyticsTracker.recordFeatureUsed(
            "safe_browsing_blocked",
            isIncognito = isTabIncognito(tabId)
        )
        updateTab(tabId) {
            it.copy(
                url = threat.url.ifBlank { it.url },
                isLoading = false,
                progress = 0,
                hasError = true,
                isSecurityBlocked = true,
                isSafeBrowsingWarning = true,
                safeBrowsingThreatBadge = threat.badge,
                safeBrowsingUrl = threat.url.ifBlank { it.url },
                isCryptoOrScamWarning = threat.isCryptoOrScam,
                safeBrowsingFlaggedReason = threat.flaggedReason,
                securityBlockTitle = threat.title,
                errorDescription = threat.description
            )
        }
    }

    override fun onSitePermissionPromptRequested(prompt: PendingSitePermissionPrompt) {
        _uiState.update { it.copy(pendingSitePermissionPrompt = prompt) }
    }

    override fun onFindResult(tabId: String, activeMatchOrdinal: Int, numberOfMatches: Int) {
        if (_uiState.value.activeTabId == tabId) {
            _uiState.update {
                it.copy(
                    findInPage = it.findInPage.copy(
                        activeMatchIndex = if (numberOfMatches > 0) activeMatchOrdinal + 1 else 0,
                        totalMatches = numberOfMatches
                    )
                )
            }
        }
    }

    override fun onScrollDirectionChanged(scrollingDown: Boolean) {
        val state = _uiState.value
        if (!state.preferences.autoHideToolbarOnScroll || state.findInPage.isActive) return
        val shouldShow = !scrollingDown
        if (state.isChromeVisible != shouldShow) {
            _uiState.update { it.copy(isChromeVisible = shouldShow) }
        }
    }

    override fun onWebScrollChanged(tabId: String, scrollY: Int) {
        val state = _uiState.value
        if (state.activeTabId != tabId) return
        val nextAtTop = when {
            scrollY <= 12 -> true
            scrollY >= 96 -> false
            else -> state.isViewportAtTop
        }
        if (state.isViewportAtTop != nextAtTop) {
            _uiState.update { it.copy(isViewportAtTop = nextAtTop) }
        }
    }

    fun onStartPageScrollChanged(firstVisibleItemIndex: Int, firstVisibleItemScrollOffset: Int) {
        val state = _uiState.value
        if (state.activeTab?.isStartPage != true) return
        val nextAtTop = when {
            firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= 12 -> true
            firstVisibleItemIndex > 0 || firstVisibleItemScrollOffset >= 96 -> false
            else -> state.isViewportAtTop
        }
        if (state.isViewportAtTop != nextAtTop) {
            _uiState.update { it.copy(isViewportAtTop = nextAtTop) }
        }
    }

    override fun onContextMenuRequested(payload: ContextMenuPayload) {
        _uiState.update {
            it.copy(
                contextMenuPayload = payload,
                activeSheet = ActiveBottomSheet.CONTEXT_MENU
            )
        }
    }

    override fun onDownloadRequested(
        url: String,
        userAgent: String?,
        contentDisposition: String?,
        mimeType: String?
    ) {
        val state = _uiState.value
        val cleanUrl = url.trim()
        if (!cleanUrl.startsWith("http://", ignoreCase = true) && !cleanUrl.startsWith("https://", ignoreCase = true)) {
            return
        }
        if (state.preferences.safeBrowsingWarningsEnabled) {
            val threat = SafeBrowsingGuard.evaluateUrl(cleanUrl)
            if (threat != null) {
                showMessage("Download blocked for your safety: ${threat.title}")
                return
            }
        }
        val isIncognito = state.activeTab?.isIncognito == true
        val guessed = android.webkit.URLUtil.guessFileName(cleanUrl, contentDisposition, mimeType)
        val requiresExplicitConfirm = state.preferences.askBeforeDownloading ||
            BrowserEngineGuards.isDangerousExecutableDownload(guessed, mimeType)
        if (requiresExplicitConfirm) {
            _uiState.update {
                it.copy(
                    pendingDownloadConfirmation = PendingDownloadConfirmation(
                        url = cleanUrl,
                        suggestedFileName = guessed,
                        userAgent = userAgent,
                        contentDisposition = contentDisposition,
                        mimeType = mimeType,
                        isIncognito = isIncognito
                    )
                )
            }
            return
        }
        downloadEngine.startDownload(
            url = cleanUrl,
            userAgent = userAgent,
            contentDisposition = contentDisposition,
            mimeType = mimeType,
            isIncognito = isIncognito,
            onStarted = { fileName ->
                val isApk = isApkDownload(fileName, mimeType.orEmpty())
                analyticsTracker.recordDownloadStarted(
                    fileName = fileName,
                    mimeType = mimeType.orEmpty(),
                    isApk = isApk,
                    isIncognito = isIncognito
                )
                showMessage("Downloading $fileName")
            },
            onPausedForWifi = { fileName ->
                showMessage("Paused $fileName — waiting for Wi-Fi")
            }
        )
    }

    override fun onFullscreenShow(view: View, callback: WebChromeClient.CustomViewCallback) {
        _fullscreenCustomView.value = view to callback
    }

    override fun onFullscreenHide() {
        _fullscreenCustomView.value = null
    }

    override fun onOpenNewTabUrl(url: String, isIncognito: Boolean) {
        val state = _uiState.value
        val currentTabId = state.activeTabId.takeIf { it.isNotBlank() }
        val openInBackground = state.preferences.openLinksInBackground
        createNewTab(
            url = url,
            isIncognito = isIncognito,
            switchToTab = !openInBackground,
            parentTabId = currentTabId
        )
        if (openInBackground) {
            showMessage("Opened in background tab")
        }
    }

    override fun onLoginFormDetected(tabId: String, pageUrl: String) {
        val state = _uiState.value
        val tab = state.tabs.firstOrNull { it.id == tabId } ?: return
        if (tab.isIncognito || !pageUrl.startsWith("https://", ignoreCase = true)) return
        if (!state.preferences.passwordManagerEnabled || state.activeTabId != tabId) return
        val tabOrigin = WebViewSessionManager.canonicalHttpsOrigin(runCatching { Uri.parse(tab.url) }.getOrNull())
        val reportedOrigin = WebViewSessionManager.canonicalHttpsOrigin(runCatching { Uri.parse(pageUrl) }.getOrNull())
            ?: return
        if (tabOrigin != null && tabOrigin != reportedOrigin) return
        if (tab.displayHost.isNotBlank() && tab.displayHost.equals(state.autofillBannerDismissedForHost, ignoreCase = true)) {
            return
        }
        val matches = passwordStore.findForHost(pageUrl).filter { cred ->
            EncryptedPasswordStore.isEquivalentOriginForAutofill(
                cred.originUrl.ifBlank { cred.host },
                pageUrl
            )
        }
        if (matches.isNotEmpty()) {
            _uiState.update {
                it.copy(autofillMatchesForActiveTab = matches)
            }
        }
    }

    override fun onLoginCredentialsCaptured(
        tabId: String,
        originUrl: String,
        username: String,
        password: String
    ) {
        val state = _uiState.value
        val tab = state.tabs.firstOrNull { it.id == tabId } ?: return
        if (tab.isIncognito || !originUrl.startsWith("https://", ignoreCase = true)) return
        if (!state.preferences.passwordManagerEnabled || !state.preferences.autoPromptSavePasswords) return
        if (!passwordStore.isVaultAvailable) return
        val capturedOrigin = WebViewSessionManager.canonicalHttpsOrigin(runCatching { Uri.parse(originUrl) }.getOrNull())
            ?: return
        val tabOrigin = WebViewSessionManager.canonicalHttpsOrigin(runCatching { Uri.parse(tab.url) }.getOrNull())
        if (tabOrigin != null && tabOrigin != capturedOrigin) return
        val host = EncryptedPasswordStore.normalizeExactHost(originUrl)
        if (host.isBlank()) return
        if (passwordStore.isHostNeverSave(host)) return
        if (passwordStore.hasExactCredential(host, username, password)) return

        val isUpdate = username.isNotBlank() && passwordStore.hasUsernameForHost(host, username)
        _uiState.update {
            it.copy(
                pendingCredentialPrompt = PendingCredentialPrompt(
                    host = host,
                    originUrl = originUrl,
                    username = username,
                    password = password,
                    isUpdate = isUpdate
                ),
                activeSheet = ActiveBottomSheet.SAVE_PASSWORD,
                isChromeVisible = true
            )
        }
    }

    override fun onReaderEligibilityDetected(tabId: String, eligible: Boolean) {
        updateTab(tabId) { it.copy(isReaderEligible = eligible) }
    }

    override fun onFileChooserRequested(request: PendingFileChooserRequest) {
        _uiState.update { it.copy(pendingFileChooser = request) }
    }

    fun resolveFileChooser(requestId: String, uris: Array<Uri>?) {
        _uiState.update {
            if (it.pendingFileChooser?.id == requestId) it.copy(pendingFileChooser = null) else it
        }
        sessionManager.resolveFileChooser(requestId, uris)
    }

    override fun onWebDialogRequested(dialog: PendingWebDialog) {
        _uiState.update { it.copy(pendingWebDialog = dialog) }
    }

    override fun onExternalAppPromptRequested(prompt: PendingExternalAppPrompt) {
        analyticsTracker.recordExternalLinkEvent("prompted", prompt.scheme)
        _uiState.update { it.copy(pendingExternalAppPrompt = prompt) }
    }

    override fun onExternalAppUnavailable(tabId: String, scheme: String) {
        analyticsTracker.recordExternalLinkEvent("unavailable", scheme)
        val label = com.fevro.browser.engine.BrowserEngineGuards.describeExternalScheme(scheme)
        showMessage("No app installed to open $label links")
    }

    fun confirmOpenExternalApp(alwaysAllow: Boolean) {
        val prompt = _uiState.value.pendingExternalAppPrompt ?: return
        _uiState.update { it.copy(pendingExternalAppPrompt = null) }
        if (alwaysAllow) {
            updatePreferences { it.copy(openLinksInExternalApps = true) }
        }
        val launched = sessionManager.openExternalAppUrl(
            tabId = prompt.tabId,
            rawUrl = prompt.rawUrl,
            scheme = prompt.scheme,
            fallbackUrl = prompt.fallbackUrl
        )
        analyticsTracker.recordExternalLinkEvent(
            outcome = if (launched) "opened" else "failed",
            scheme = prompt.scheme
        )
    }

    fun openExternalFallbackInternally() {
        val prompt = _uiState.value.pendingExternalAppPrompt ?: return
        _uiState.update { it.copy(pendingExternalAppPrompt = null) }
        val fallback = prompt.fallbackUrl
        if (!fallback.isNullOrBlank()) {
            sessionManager.loadExternalFallbackUrl(prompt.tabId, fallback)
            analyticsTracker.recordExternalLinkEvent("fallback_internal", prompt.scheme)
        } else {
            analyticsTracker.recordExternalLinkEvent("cancelled", prompt.scheme)
        }
    }

    fun dismissExternalAppPrompt() {
        val prompt = _uiState.value.pendingExternalAppPrompt ?: return
        _uiState.update { it.copy(pendingExternalAppPrompt = null) }
        analyticsTracker.recordExternalLinkEvent("cancelled", prompt.scheme)
    }

    fun resolveJsAlert(dialogId: String) {
        _uiState.update {
            if (it.pendingWebDialog?.id == dialogId) it.copy(pendingWebDialog = null) else it
        }
        sessionManager.resolveJsAlert(dialogId)
    }

    fun resolveJsConfirm(dialogId: String, confirmed: Boolean) {
        _uiState.update {
            if (it.pendingWebDialog?.id == dialogId) it.copy(pendingWebDialog = null) else it
        }
        sessionManager.resolveJsConfirm(dialogId, confirmed)
    }

    fun resolveJsPrompt(dialogId: String, value: String?) {
        _uiState.update {
            if (it.pendingWebDialog?.id == dialogId) it.copy(pendingWebDialog = null) else it
        }
        sessionManager.resolveJsPrompt(dialogId, value)
    }

    fun resolveHttpAuth(dialogId: String, username: String?, password: String?) {
        _uiState.update {
            if (it.pendingWebDialog?.id == dialogId) it.copy(pendingWebDialog = null) else it
        }
        sessionManager.resolveHttpAuth(dialogId, username, password)
    }

    override fun onWebMediaStateChanged(
        tabId: String,
        isPlaying: Boolean,
        isEnded: Boolean,
        title: String,
        subtitle: String,
        isVideo: Boolean,
        videoWidth: Int,
        videoHeight: Int
    ) {
        val tab = _uiState.value.tabs.firstOrNull { it.id == tabId }
        val isIncognitoTab = tab?.isIncognito == true
        val resolvedTitle = title.ifBlank { tab?.title.orEmpty() }.ifBlank { "Web Media" }
        val resolvedSubtitle = subtitle.ifBlank { tab?.displayHost.orEmpty() }.ifBlank { "Fevro Browser" }
        if (isEnded) {
            clearMediaStateForTab(tabId)
            return
        }
        _uiState.update {
            it.copy(
                activeMediaTabId = tabId,
                activeMediaTitle = if (isIncognitoTab) "Private media" else resolvedTitle,
                isWebMediaPlaying = isPlaying,
                isWebVideoPlaying = isPlaying && isVideo,
                activeVideoWidth = if (isVideo && videoWidth > 0) videoWidth else if (!isPlaying) it.activeVideoWidth else 0,
                activeVideoHeight = if (isVideo && videoHeight > 0) videoHeight else if (!isPlaying) it.activeVideoHeight else 0
            )
        }
        val shouldShowNotification = isPlaying && _uiState.value.preferences.backgroundAudioEnabled
        BrowserMediaHub.updateMedia(
            context = getApplication(),
            source = BrowserMediaSource.WEB_MEDIA,
            tabId = tabId,
            title = resolvedTitle,
            subtitle = resolvedSubtitle,
            isPlaying = isPlaying,
            supportsSkip = true,
            isIncognito = isIncognitoTab,
            showNotification = shouldShowNotification
        )
    }

    override fun onConsoleMessageLogged(
        tabId: String,
        level: DevConsoleLevel,
        message: String,
        source: String,
        lineNumber: Int
    ) {
        appendDevConsoleEntry(
            tabId = tabId,
            entry = DevConsoleEntry(
                level = level,
                message = message,
                source = source,
                lineNumber = lineNumber
            )
        )
    }

    override fun onElementZapperSelection(
        tabId: String,
        selector: String,
        matchCount: Int,
        hiddenCount: Int
    ) {
        _uiState.update { state ->
            if (!state.elementZapper.isActive || state.elementZapper.tabId != tabId) {
                state
            } else {
                state.copy(
                    elementZapper = state.elementZapper.copy(
                        selectedSelector = selector,
                        matchCount = matchCount,
                        hiddenCount = hiddenCount
                    )
                )
            }
        }
    }

    override fun onNetworkRequestLogged(tabId: String, entry: com.fevro.browser.engine.DevNetworkEntry) {
        synchronized(pendingNetworkLogsByTab) {
            val list = pendingNetworkLogsByTab.getOrPut(tabId) { mutableListOf() }
            if (list.size < 250) list.add(entry)
        }
        if (networkLogFlushJob?.isActive != true) {
            networkLogFlushJob = viewModelScope.launch {
                delay(220)
                val snapshot = synchronized(pendingNetworkLogsByTab) {
                    if (pendingNetworkLogsByTab.isEmpty()) emptyMap()
                    else pendingNetworkLogsByTab.mapValues { it.value.toList() }.also {
                        pendingNetworkLogsByTab.clear()
                    }
                }
                if (snapshot.isNotEmpty()) {
                    _uiState.update { state ->
                        val merged = state.devNetworkEntriesByTab.toMutableMap()
                        snapshot.forEach { (tid, batch) ->
                            val existing = merged[tid].orEmpty()
                            merged[tid] = (existing + batch).takeLast(220)
                        }
                        state.copy(devNetworkEntriesByTab = merged)
                    }
                }
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        autoRefreshJobsByTab.values.forEach { it.cancel() }
        autoRefreshJobsByTab.clear()
        networkMonitor.release()
        downloadEngine.release()
        readerTtsController.release()
        BrowserMediaHub.stopMedia(getApplication())
        sessionManager.destroyAll()
    }

    companion object {
        private const val TAG = "BrowserViewModel"

        private val SEARCH_ENGINE_EXACT_HOSTS = setOf(
            "duckduckgo.com",
            "html.duckduckgo.com",
            "lite.duckduckgo.com",
            "bing.com",
            "search.brave.com",
            "search.yahoo.com",
            "yahoo.com",
            "ecosia.org",
            "startpage.com",
            "qwant.com",
            "baidu.com",
            "kagi.com",
            "perplexity.ai",
            "ask.com",
            "search.aol.com",
            "metager.org",
            "mojeek.com",
            "swisscows.com",
            "dogpile.com",
            "presearch.com",
            "you.com",
            "naver.com",
            "search.naver.com"
        )

        private val SEARCH_ENGINE_DOMAIN_PREFIXES = listOf(
            "google",
            "yandex",
            "searx"
        )

        internal fun parseReaderJson(jsonStr: String?, url: String, fallbackTitle: String): ReaderArticle? {
            if (jsonStr.isNullOrBlank()) return null
            return runCatching {
                val obj = JSONObject(jsonStr)
                val blocksArray = obj.optJSONArray("blocks")
                val blocks = mutableListOf<ReaderBlock>()
                if (blocksArray != null) {
                    for (i in 0 until blocksArray.length()) {
                        val b = blocksArray.getJSONObject(i)
                        val text = b.optString("text", "").trim()
                        if (text.isNotEmpty()) {
                            blocks.add(
                                ReaderBlock(
                                    kind = b.optString("kind", "paragraph"),
                                    text = text
                                )
                            )
                        }
                    }
                }
                if (blocks.isEmpty()) return null
                val rawLeadImage = obj.optString("leadImageUrl", "").trim()
                val safeLeadImage = if (SecureDnsResolver.isPublicRemoteHttpsUrl(rawLeadImage)) rawLeadImage else ""
                ReaderArticle(
                    title = obj.optString("title").ifBlank { fallbackTitle },
                    byline = obj.optString("byline", ""),
                    siteName = obj.optString("siteName", ""),
                    url = url,
                    wordCount = obj.optInt("wordCount", blocks.sumOf { it.text.split(Regex("\\s+")).size }),
                    blocks = blocks,
                    publishedDate = obj.optString("publishedDate", ""),
                    leadImageUrl = safeLeadImage,
                    strippedClutterCount = obj.optInt("strippedClutterCount", 0)
                )
            }.getOrNull()
        }

        internal fun evaluatePipEligibility(
            activeTab: TabSession?,
            activeOverlay: ActiveOverlay,
            hasFullscreenView: Boolean,
            activeMediaTabId: String?,
            isWebMediaPlaying: Boolean,
            isWebVideoPlaying: Boolean
        ): Boolean {
            if (activeTab == null || activeTab.isStartPage || activeTab.hasError) return false
            if (activeOverlay != ActiveOverlay.NONE) return false
            if (hasFullscreenView) {
                val explicitlyPaused = activeMediaTabId == activeTab.id && !isWebMediaPlaying
                return !explicitlyPaused
            }
            return isWebVideoPlaying && activeMediaTabId == activeTab.id
        }

        internal fun computeSafePipAspectRatio(videoWidth: Int, videoHeight: Int): Pair<Int, Int> {
            if (videoWidth <= 0 || videoHeight <= 0) return 16 to 9
            val ratio = videoWidth.toFloat() / videoHeight.toFloat()
            return when {
                ratio < 0.42f -> 42 to 100
                ratio > 2.39f -> 239 to 100
                else -> {
                    val scaledW = (ratio * 1000f).toInt().coerceIn(420, 2390)
                    scaledW to 1000
                }
            }
        }
    }
}
