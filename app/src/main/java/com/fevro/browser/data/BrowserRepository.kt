package com.fevro.browser.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.fevro.browser.engine.SwiftShieldEngine
import com.fevro.browser.engine.TrackerCategory
import com.fevro.browser.viewmodel.SearchEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import com.fevro.browser.engine.SecureDnsResolver
import okhttp3.ConnectionSpec
import okhttp3.CookieJar
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.UUID
import java.util.concurrent.TimeUnit

data class FilterUpdateSummary(
    val updatedSubscriptions: Int,
    val totalRulesLoaded: Int,
    val failedNames: List<String>
)

class BrowserRepository(
    private val context: Context,
    private val database: SwiftWebDatabase,
    val preferencesStore: BrowserPreferencesStore
) {
    private val bookmarkDao = database.bookmarkDao()
    private val historyDao = database.historyDao()
    private val downloadDao = database.downloadDao()
    private val filterDao = database.filterDao()
    private val allowlistDao = database.shieldAllowlistDao()
    private val customEngineDao = database.customSearchEngineDao()
    private val sitePermissionDao = database.sitePermissionDao()
    private val readingListDao = database.readingListDao()
    private val tabSessionDao = database.tabSessionDao()
    private val searchHistoryDao = database.searchHistoryDao()
    private val siteTrackerDao = database.siteTrackerDao()
    private val newsFeedSourceDao = database.newsFeedSourceDao()

    private val historyPruneCounter = java.util.concurrent.atomic.AtomicInteger(0)

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .dns(SecureDnsResolver.PublicOnlyDns)
            .connectionSpecs(listOf(ConnectionSpec.MODERN_TLS))
            .cookieJar(CookieJar.NO_COOKIES)
            .connectTimeout(12, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()
    }

    private fun executePublicHttpsGet(initialUrl: String): okhttp3.Response? {
        var currentUrl = initialUrl
        for (hop in 0..3) {
            if (!SecureDnsResolver.isPublicRemoteHttpsUrl(currentUrl)) return null
            val req = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "Browser-Shield/1.0")
                .build()
            val response = httpClient.newCall(req).execute()
            val code = response.code
            val isRedirect = code == 301 || code == 302 || code == 303 || code == 307 || code == 308
            if (!isRedirect) return response
            val location = response.header("Location")
            val nextUrl = if (!location.isNullOrBlank()) response.request.url.resolve(location)?.toString() else null
            response.close()
            if (nextUrl.isNullOrBlank() || !SecureDnsResolver.isPublicRemoteHttpsUrl(nextUrl)) {
                return null
            }
            currentUrl = nextUrl
        }
        return null
    }

    val preferencesFlow: Flow<BrowserPreferencesState> = preferencesStore.preferencesFlow
    val bookmarksFlow: Flow<List<BookmarkEntity>> = bookmarkDao.observeAll()
    val speedDialsFlow: Flow<List<BookmarkEntity>> = bookmarkDao.observeSpeedDials()
    val historyFlow: Flow<List<HistoryEntity>> = historyDao.observeRecent()
    val downloadsFlow: Flow<List<DownloadEntity>> = downloadDao.observeAll()
    val filterSubscriptionsFlow: Flow<List<FilterSubscriptionEntity>> = filterDao.observeSubscriptions()
    val activeBlockedDomainsFlow: Flow<List<String>> = filterDao.observeActiveBlockedDomains()
    val userCustomRulesFlow: Flow<List<FilterRuleEntity>> = filterDao.observeUserCustomRules()
    val allowlistFlow: Flow<List<ShieldAllowlistEntity>> = allowlistDao.observeAll()
    val sitePermissionsFlow: Flow<List<SitePermissionEntity>> = sitePermissionDao.observeAll()
    val readingListFlow: Flow<List<ReadingListEntity>> = readingListDao.observeAll()
    val mostSearchedFlow: Flow<List<SearchQueryHistoryEntity>> = searchHistoryDao.observeMostSearched()
    val siteTrackerStatsFlow: Flow<List<SiteTrackerStatsEntity>> = siteTrackerDao.observeAllSiteStats()
    val siteTrackerExceptionsFlow: Flow<List<SiteTrackerExceptionEntity>> = siteTrackerDao.observeAllExceptions()
    val newsFeedSourcesFlow: Flow<List<NewsFeedSourceEntity>> = newsFeedSourceDao.observeAll()

    val allSearchEnginesFlow: Flow<List<SearchEngine>> = combine(
        customEngineDao.observeAll(),
        RegionDetector.isChinaMainlandFlow
    ) { custom, isChina ->
        val builtIn = if (isChina) CHINA_SEARCH_ENGINES else GLOBAL_SEARCH_ENGINES
        builtIn + custom.map {
            SearchEngine(
                id = it.id,
                name = it.name,
                searchUrlTemplate = it.searchUrlTemplate,
                isCustom = true
            )
        }
    }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val existingBookmarks = bookmarkDao.getAllOnce()
        val legacySeedUrls = setOf(
            "https://en.wikipedia.org",
            "https://duckduckgo.com",
            "https://github.com",
            "https://news.ycombinator.com",
            "https://developer.mozilla.org",
            "https://www.reddit.com"
        )
        val isUntouchedLegacySeed = existingBookmarks.size == legacySeedUrls.size &&
            existingBookmarks.all { it.isSpeedDial && it.url in legacySeedUrls }
        val globalSeedUrls = setOf(
            "https://www.google.com",
            "https://m.youtube.com",
            "https://en.wikipedia.org",
            "https://www.amazon.com",
            "https://www.instagram.com",
            "https://x.com",
            "https://www.reddit.com"
        )
        val isChinaMainland = RegionDetector.isChinaMainland
        val shouldMigrateGlobalSeedToChina = isChinaMainland &&
            existingBookmarks.size == globalSeedUrls.size &&
            existingBookmarks.all { it.isSpeedDial && it.url in globalSeedUrls }

        if (existingBookmarks.isEmpty() || isUntouchedLegacySeed || shouldMigrateGlobalSeedToChina) {
            if (isUntouchedLegacySeed || shouldMigrateGlobalSeedToChina) {
                existingBookmarks.forEach { bookmarkDao.deleteById(it.id) }
            }
            val now = System.currentTimeMillis()
            bookmarkDao.insertAll(defaultSpeedDialBookmarks(now, chinaEdition = isChinaMainland))
        }
        if (filterDao.subscriptionCount() == 0) {
            val now = System.currentTimeMillis()
            val remoteDefaultsEnabled = !isChinaMainland
            filterDao.insertSubscriptions(
                listOf(
                    FilterSubscriptionEntity(
                        id = "sub_ads_peterlowe",
                        name = "Peter Lowe's Ad & Tracking Server List",
                        category = "ADS",
                        sourceUrl = "https://pgl.yoyo.org/adservers/serverlist.php?hostformat=hosts&showintro=0&mimetype=plaintext",
                        isEnabled = remoteDefaultsEnabled,
                        ruleCount = SwiftShieldEngine.BASELINE_AD_DOMAINS.size,
                        lastUpdatedAt = now,
                        isBuiltIn = true
                    ),
                    FilterSubscriptionEntity(
                        id = "sub_trackers_stevenblack",
                        name = "Adware & Trackers Compact Hosts",
                        category = "TRACKERS",
                        sourceUrl = "https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts",
                        isEnabled = false,
                        ruleCount = SwiftShieldEngine.BASELINE_TRACKER_DOMAINS.size,
                        lastUpdatedAt = now,
                        isBuiltIn = true
                    ),
                    FilterSubscriptionEntity(
                        id = "sub_annoyances_core",
                        name = "Mobile Annoyances & Cookie Banners",
                        category = "ANNOYANCES",
                        sourceUrl = "https://v.firebog.net/hosts/AdguardDNS.txt",
                        isEnabled = remoteDefaultsEnabled,
                        ruleCount = SwiftShieldEngine.BASELINE_ANNOYANCE_DOMAINS.size,
                        lastUpdatedAt = now,
                        isBuiltIn = true
                    )
                )
            )
        }
        if (newsFeedSourceDao.count() == 0) {
            newsFeedSourceDao.insertAll(defaultCuratedNewsSources(chinaEdition = isChinaMainland))
        } else if (isChinaMainland) {
            val existingSources = newsFeedSourceDao.getAllOnce()
            val allBuiltInWestern = existingSources.isNotEmpty() &&
                existingSources.all { it.isBuiltIn && !it.id.startsWith("feed_cn_") }
            if (allBuiltInWestern) {
                newsFeedSourceDao.clearAll()
                newsFeedSourceDao.insertAll(defaultCuratedNewsSources(chinaEdition = true))
            }
        }
    }

    // --- Bookmarks & Speed Dial ---
    suspend fun isBookmarked(url: String): Boolean = bookmarkDao.findByUrl(url) != null

    suspend fun upsertBookmark(title: String, url: String, folder: String = "General", isSpeedDial: Boolean = false) {
        val existing = bookmarkDao.findByUrl(url)
        if (existing != null) {
            bookmarkDao.update(existing.copy(title = title.ifBlank { url }, folder = folder, isSpeedDial = isSpeedDial))
        } else {
            bookmarkDao.upsert(BookmarkEntity(title = title.ifBlank { url }, url = url, folder = folder, isSpeedDial = isSpeedDial))
        }
    }

    suspend fun toggleSpeedDial(bookmark: BookmarkEntity) {
        bookmarkDao.update(bookmark.copy(isSpeedDial = !bookmark.isSpeedDial))
    }

    suspend fun updateBookmark(bookmark: BookmarkEntity, title: String, url: String) {
        bookmarkDao.update(
            bookmark.copy(
                title = title.ifBlank { url },
                url = url
            )
        )
    }

    suspend fun deleteBookmark(id: Long) = bookmarkDao.deleteById(id)
    suspend fun deleteBookmarkByUrl(url: String) = bookmarkDao.deleteByUrl(url)

    // --- History ---
    suspend fun recordHistory(title: String, url: String) {
        if (url.isBlank() || url.startsWith("about:")) return
        historyDao.insert(HistoryEntity(title = title.ifBlank { url }, url = url))
        if (historyPruneCounter.incrementAndGet() % 25 == 0) {
            historyDao.pruneOldHistory(5000)
        }
    }

    suspend fun searchHistory(query: String): List<HistoryEntity> = historyDao.search(query)
    suspend fun deleteHistoryItem(id: Long) = historyDao.deleteById(id)
    suspend fun clearHistorySince(sinceMillis: Long) = historyDao.deleteSince(sinceMillis)
    suspend fun clearAllHistory() = historyDao.clearAll()

    // --- Downloads ---
    suspend fun deleteDownloadRecord(id: Long) = downloadDao.deleteById(id)
    suspend fun clearDownloadRecords() = downloadDao.clearAll()

    // --- Shield Allowlist & Custom Rules ---
    suspend fun setSiteAllowed(host: String, allowed: Boolean) {
        val normalized = SwiftShieldEngine.normalizeHost(host)
        if (normalized.isBlank()) return
        if (allowed) {
            allowlistDao.allowHost(ShieldAllowlistEntity(host = normalized))
        } else {
            allowlistDao.removeHost(normalized)
        }
    }

    suspend fun clearAllowlistedHosts() {
        allowlistDao.clearAll()
    }

    suspend fun addCustomBlockedDomain(domain: String) {
        val normalized = SwiftShieldEngine.normalizeHost(domain)
        if (normalized.contains('.')) {
            filterDao.insertRule(FilterRuleEntity(domain = normalized, subscriptionId = "user_custom", isUserCustom = true))
        }
    }

    suspend fun removeCustomBlockedDomain(domain: String) {
        filterDao.deleteUserCustomRule(domain)
    }

    suspend fun toggleFilterSubscription(id: String, enabled: Boolean) {
        filterDao.setSubscriptionEnabled(id, enabled)
    }

    suspend fun addCustomFilterSubscription(name: String, url: String): FilterSubscriptionEntity? {
        val trimmed = url.trim()
        val cleanUrl = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
            trimmed.contains("://") -> return null
            else -> "https://$trimmed"
        }
        if (!SecureDnsResolver.isPublicRemoteHttpsUrl(cleanUrl)) return null
        val entity = FilterSubscriptionEntity(
            id = "custom_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { "Custom Filter List" },
            category = "CUSTOM",
            sourceUrl = cleanUrl,
            isEnabled = true,
            ruleCount = 0,
            lastUpdatedAt = 0L,
            isBuiltIn = false
        )
        filterDao.upsertSubscription(entity)
        return entity
    }

    suspend fun deleteCustomFilterSubscription(id: String) {
        filterDao.deleteRulesForSubscription(id)
        filterDao.deleteCustomSubscription(id)
    }

    /**
     * Fetches and parses all enabled filter list subscriptions from their live remote URLs,
     * refreshing the local Room database atomically.
     */
    suspend fun updateAllFilterLists(respectWifiOnly: Boolean, wifiOnlyEnabled: Boolean): FilterUpdateSummary =
        withContext(Dispatchers.IO) {
            if (respectWifiOnly && wifiOnlyEnabled && !isOnWifi()) {
                return@withContext FilterUpdateSummary(0, 0, listOf("Skipped (Wi-Fi only enabled)"))
            }
            val maxFilterListBytes = 5 * 1024 * 1024
            val subs = filterDao.getSubscriptions().filter {
                it.isEnabled && SecureDnsResolver.isPublicRemoteHttpsUrl(it.sourceUrl)
            }
            var updatedCount = 0
            var totalRules = 0
            val failed = mutableListOf<String>()

            for (sub in subs) {
                try {
                    val response = executePublicHttpsGet(sub.sourceUrl)
                    if (response == null) {
                        failed.add(sub.name)
                        continue
                    }
                    response.use { resp ->
                        if (resp.isSuccessful && SecureDnsResolver.isPublicRemoteHttpsUrl(resp.request.url.toString())) {
                            val bodyText = resp.body?.byteStream()?.use { stream ->
                                val out = java.io.ByteArrayOutputStream()
                                val buf = ByteArray(8192)
                                var total = 0
                                while (true) {
                                    val read = stream.read(buf)
                                    if (read < 0) break
                                    total += read
                                    if (total > maxFilterListBytes) break
                                    out.write(buf, 0, read)
                                }
                                out.toString(Charsets.UTF_8.name())
                            }.orEmpty()
                            val domains = SwiftShieldEngine.parseFilterListText(bodyText, maxRules = 12000)
                            if (domains.isNotEmpty()) {
                                filterDao.replaceSubscriptionRules(
                                    subscriptionId = sub.id,
                                    domains = domains,
                                    updatedAt = System.currentTimeMillis()
                                )
                                updatedCount++
                                totalRules += domains.size
                            } else {
                                failed.add(sub.name)
                            }
                        } else {
                            failed.add(sub.name)
                        }
                    }
                } catch (_: Exception) {
                    failed.add(sub.name)
                }
            }
            FilterUpdateSummary(updatedCount, totalRules, failed)
        }

    suspend fun shouldAutoUpdateFilters(prefs: BrowserPreferencesState): Boolean = withContext(Dispatchers.IO) {
        if (!prefs.shieldEnabledGlobally || prefs.filterUpdateCadence == FilterUpdateCadence.MANUAL) {
            return@withContext false
        }
        val subs = filterDao.getSubscriptions().filter { it.isEnabled }
        if (subs.isEmpty()) return@withContext false
        val oldestUpdate = subs.minOf { it.lastUpdatedAt }
        val elapsed = System.currentTimeMillis() - oldestUpdate
        elapsed >= prefs.filterUpdateCadence.intervalMillis
    }

    private fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    // --- Custom Search Engines ---
    suspend fun addCustomSearchEngine(name: String, templateUrl: String): SearchEngine? {
        val raw = templateUrl.trim()
        if (raw.isBlank()) return null
        val lower = raw.lowercase()
        val hasScheme = raw.contains(":") && !raw.startsWith("http://", true) && !raw.startsWith("https://", true) &&
            Regex("^[a-z][a-z0-9+.-]*:.*").matches(lower)
        if (hasScheme) return null
        val normalizedTemplate = if (raw.contains("{query}")) raw else "$raw{query}"
        val fullUrl = when {
            normalizedTemplate.startsWith("https://", ignoreCase = true) -> normalizedTemplate
            normalizedTemplate.startsWith("http://", ignoreCase = true) -> normalizedTemplate
            else -> "https://$normalizedTemplate"
        }
        val id = "custom_${UUID.randomUUID().toString().take(8)}"
        customEngineDao.upsert(CustomSearchEngineEntity(id = id, name = name.trim(), searchUrlTemplate = fullUrl))
        return SearchEngine(id = id, name = name.trim(), searchUrlTemplate = fullUrl, isCustom = true)
    }

    suspend fun deleteCustomSearchEngine(id: String) = customEngineDao.deleteById(id)

    // --- Per-Site Permissions ---
    suspend fun getSitePermission(host: String): SitePermissionEntity? {
        val normalized = SwiftShieldEngine.normalizeHost(host)
        if (normalized.isBlank()) return null
        return sitePermissionDao.getForHost(normalized)
    }

    suspend fun upsertSitePermission(permission: SitePermissionEntity) {
        val normalized = SwiftShieldEngine.normalizeHost(permission.host)
        if (normalized.isBlank()) return
        val cleaned = permission.copy(host = normalized, updatedAt = System.currentTimeMillis())
        if (!cleaned.hasAnyCustomOverride) {
            sitePermissionDao.deleteForHost(normalized)
        } else {
            sitePermissionDao.upsert(cleaned)
        }
    }

    suspend fun resetSitePermission(host: String) {
        val normalized = SwiftShieldEngine.normalizeHost(host)
        if (normalized.isBlank()) return
        sitePermissionDao.deleteForHost(normalized)
    }

    suspend fun clearAllSitePermissions() {
        sitePermissionDao.clearAll()
    }

    // --- Offline Reading List ---
    suspend fun saveReadingListItem(item: ReadingListEntity) {
        val existing = readingListDao.findByUrl(item.url)
        if (existing != null) {
            readingListDao.upsert(
                item.copy(
                    id = existing.id,
                    isRead = false,
                    savedAt = System.currentTimeMillis()
                )
            )
        } else {
            readingListDao.upsert(item.copy(savedAt = System.currentTimeMillis()))
        }
    }

    suspend fun setReadingListRead(id: Long, isRead: Boolean) = readingListDao.setRead(id, isRead)
    suspend fun deleteReadingListItem(id: Long) = readingListDao.deleteById(id)
    suspend fun deleteReadingListByUrl(url: String) = readingListDao.deleteByUrl(url)
    suspend fun clearReadReadingListItems() = readingListDao.clearReadItems()

    // --- Persisted Open Tabs & Tab Groups ---
    suspend fun loadPersistedSession(): Pair<List<PersistedTabGroupEntity>, List<PersistedTabEntity>> =
        withContext(Dispatchers.IO) {
            val groups = tabSessionDao.getAllGroupsOnce()
            val tabs = tabSessionDao.getAllTabsOnce()
            groups to tabs
        }

    suspend fun savePersistedSession(
        groups: List<PersistedTabGroupEntity>,
        tabs: List<PersistedTabEntity>
    ) = withContext(Dispatchers.IO) {
        tabSessionDao.replaceSession(groups, tabs)
    }

    // --- Search Query History ("Most Searched") ---
    suspend fun recordSearchQuery(rawQuery: String) = withContext(Dispatchers.IO) {
        val clean = rawQuery.trim()
        if (clean.length < 2) return@withContext
        val normalized = clean.lowercase().replace(Regex("\\s+"), " ")
        val existing = searchHistoryDao.findByNormalized(normalized)
        val now = System.currentTimeMillis()
        if (existing != null) {
            searchHistoryDao.upsert(
                existing.copy(
                    query = clean,
                    searchCount = existing.searchCount + 1,
                    lastSearchedAt = now
                )
            )
        } else {
            searchHistoryDao.upsert(
                SearchQueryHistoryEntity(
                    normalizedQuery = normalized,
                    query = clean,
                    searchCount = 1,
                    lastSearchedAt = now
                )
            )
        }
    }

    suspend fun deleteSearchQuery(normalizedQuery: String) = withContext(Dispatchers.IO) {
        searchHistoryDao.deleteByNormalized(normalizedQuery)
    }

    suspend fun clearSearchHistory() = withContext(Dispatchers.IO) {
        searchHistoryDao.clearAll()
    }

    // --- Site Tracker History & Per-Site Tracker Exceptions (Strictly Device-Local) ---
    suspend fun recordSiteTrackerBatch(
        siteHost: String,
        blockedTotalDelta: Long,
        categoryCounts: Map<TrackerCategory, Long>,
        companiesSeen: Collection<String>,
        uniqueTrackersOnPage: Int
    ) = withContext(Dispatchers.IO) {
        val normSite = SwiftShieldEngine.normalizeHost(siteHost)
        if (normSite.isBlank() || blockedTotalDelta <= 0L) return@withContext
        val existing = siteTrackerDao.getStatsForSite(normSite)
        val mergedCompanies = LinkedHashSet<String>().apply {
            existing?.topCompanies?.forEach { add(it) }
            companiesSeen.forEach { c ->
                val clean = c.trim()
                if (clean.isNotBlank()) add(clean)
            }
        }.take(6).joinToString(",")

        val analyticsDelta = categoryCounts[TrackerCategory.ANALYTICS] ?: 0L
        val adsDelta = categoryCounts[TrackerCategory.ADVERTISING] ?: 0L
        val socialDelta = categoryCounts[TrackerCategory.SOCIAL] ?: 0L
        val fpDelta = (categoryCounts[TrackerCategory.FINGERPRINTING] ?: 0L) +
            (categoryCounts[TrackerCategory.CRYPTOMINER] ?: 0L)
        val otherDelta = (categoryCounts[TrackerCategory.ANNOYANCE] ?: 0L) +
            (categoryCounts[TrackerCategory.CUSTOM] ?: 0L)

        siteTrackerDao.upsertSiteStats(
            SiteTrackerStatsEntity(
                siteHost = normSite,
                totalBlocked = (existing?.totalBlocked ?: 0L) + blockedTotalDelta,
                analyticsBlocked = (existing?.analyticsBlocked ?: 0L) + analyticsDelta,
                adsBlocked = (existing?.adsBlocked ?: 0L) + adsDelta,
                socialBlocked = (existing?.socialBlocked ?: 0L) + socialDelta,
                fingerprintingBlocked = (existing?.fingerprintingBlocked ?: 0L) + fpDelta,
                otherBlocked = (existing?.otherBlocked ?: 0L) + otherDelta,
                uniqueTrackersCount = maxOf(existing?.uniqueTrackersCount ?: 0, uniqueTrackersOnPage),
                topCompaniesCsv = mergedCompanies,
                lastVisitedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun setSiteTrackerException(siteHost: String, trackerHost: String, allowTracker: Boolean) =
        withContext(Dispatchers.IO) {
            val normSite = SwiftShieldEngine.normalizeHost(siteHost)
            val normTracker = SwiftShieldEngine.normalizeHost(trackerHost)
            if (normSite.isBlank() || normTracker.isBlank()) return@withContext
            siteTrackerDao.upsertException(
                SiteTrackerExceptionEntity(
                    siteHost = normSite,
                    trackerHost = normTracker,
                    allowTracker = allowTracker,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

    suspend fun removeSiteTrackerException(siteHost: String, trackerHost: String) =
        withContext(Dispatchers.IO) {
            val normSite = SwiftShieldEngine.normalizeHost(siteHost)
            val normTracker = SwiftShieldEngine.normalizeHost(trackerHost)
            if (normSite.isBlank() || normTracker.isBlank()) return@withContext
            siteTrackerDao.deleteException(normSite, normTracker)
        }

    suspend fun deleteSiteTrackerStats(siteHost: String) = withContext(Dispatchers.IO) {
        val normSite = SwiftShieldEngine.normalizeHost(siteHost)
        if (normSite.isBlank()) return@withContext
        siteTrackerDao.deleteSiteStats(normSite)
    }

    suspend fun clearAllSiteTrackerStats() = withContext(Dispatchers.IO) {
        siteTrackerDao.clearAllSiteStats()
    }

    suspend fun clearAllSiteTrackerExceptions() = withContext(Dispatchers.IO) {
        siteTrackerDao.clearAllExceptions()
    }

    // --- News Feed Manager Sources ---
    suspend fun getNewsFeedSourcesOnce(): List<NewsFeedSourceEntity> = withContext(Dispatchers.IO) {
        val current = newsFeedSourceDao.getAllOnce()
        if (current.isEmpty()) {
            val defaults = defaultCuratedNewsSources()
            newsFeedSourceDao.insertAll(defaults)
            defaults
        } else {
            current
        }
    }

    suspend fun toggleNewsFeedSource(id: String, enabled: Boolean) = withContext(Dispatchers.IO) {
        newsFeedSourceDao.setEnabled(id, enabled)
    }

    suspend fun addCustomNewsFeedSource(
        name: String,
        feedUrl: String,
        categoryName: String,
        articleCount: Int = 0
    ): NewsFeedSourceEntity? = withContext(Dispatchers.IO) {
        val normalized = normalizeHttpsFeedUrl(feedUrl) ?: return@withContext null
        val existing = newsFeedSourceDao.findByUrl(normalized)
        if (existing != null) {
            val updated = existing.copy(
                name = name.trim().ifBlank { existing.name },
                categoryName = categoryName,
                isEnabled = true,
                lastArticleCount = if (articleCount > 0) articleCount else existing.lastArticleCount,
                lastFetchedAt = if (articleCount > 0) System.currentTimeMillis() else existing.lastFetchedAt
            )
            newsFeedSourceDao.upsert(updated)
            return@withContext updated
        }
        val entity = NewsFeedSourceEntity(
            id = "feed_custom_${UUID.randomUUID().toString().take(8)}",
            name = name.trim().ifBlank { SwiftShieldEngine.normalizeHost(normalized).ifBlank { "Custom Feed" } },
            feedUrl = normalized,
            categoryName = categoryName,
            isEnabled = true,
            isBuiltIn = false,
            lastFetchedAt = if (articleCount > 0) System.currentTimeMillis() else 0L,
            lastArticleCount = articleCount,
            addedAt = System.currentTimeMillis()
        )
        newsFeedSourceDao.upsert(entity)
        entity
    }

    suspend fun updateNewsFeedSourceStats(id: String, fetchedAt: Long, articleCount: Int) = withContext(Dispatchers.IO) {
        newsFeedSourceDao.updateFetchStats(id, fetchedAt, articleCount)
    }

    suspend fun deleteCustomNewsFeedSource(id: String) = withContext(Dispatchers.IO) {
        newsFeedSourceDao.deleteCustomById(id)
    }

    suspend fun resetNewsFeedSourcesToDefaults() = withContext(Dispatchers.IO) {
        newsFeedSourceDao.clearAll()
        newsFeedSourceDao.insertAll(defaultCuratedNewsSources())
    }

    companion object {
        fun normalizeHttpsFeedUrl(rawUrl: String): String? {
            val trimmed = rawUrl.trim()
            if (trimmed.isBlank()) return null
            val candidate = when {
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
                trimmed.startsWith("http://", ignoreCase = true) -> "https://" + trimmed.substring(7)
                trimmed.contains("://") -> return null
                else -> "https://$trimmed"
            }
            return candidate.takeIf { SecureDnsResolver.isPublicRemoteHttpsUrl(it) }
        }

        fun defaultSpeedDialBookmarks(
            now: Long = System.currentTimeMillis(),
            chinaEdition: Boolean = RegionDetector.isChinaMainland
        ): List<BookmarkEntity> = if (chinaEdition) {
            listOf(
                BookmarkEntity(title = "百度", url = "https://m.baidu.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 7000),
                BookmarkEntity(title = "必应", url = "https://cn.bing.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 6000),
                BookmarkEntity(title = "哔哩哔哩", url = "https://m.bilibili.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 5000),
                BookmarkEntity(title = "知乎", url = "https://www.zhihu.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 4000),
                BookmarkEntity(title = "微博", url = "https://m.weibo.cn", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 3000),
                BookmarkEntity(title = "京东", url = "https://m.jd.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 2000),
                BookmarkEntity(title = "百度百科", url = "https://baike.baidu.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 1000)
            )
        } else {
            listOf(
                BookmarkEntity(title = "Google", url = "https://www.google.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 7000),
                BookmarkEntity(title = "YouTube", url = "https://m.youtube.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 6000),
                BookmarkEntity(title = "Wikipedia", url = "https://en.wikipedia.org", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 5000),
                BookmarkEntity(title = "Amazon", url = "https://www.amazon.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 4000),
                BookmarkEntity(title = "Instagram", url = "https://www.instagram.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 3000),
                BookmarkEntity(title = "X", url = "https://x.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 2000),
                BookmarkEntity(title = "Reddit", url = "https://www.reddit.com", folder = "Speed Dial", isSpeedDial = true, createdAt = now - 1000)
            )
        }

        fun defaultCuratedNewsSources(
            chinaEdition: Boolean = RegionDetector.isChinaMainland
        ): List<NewsFeedSourceEntity> = if (chinaEdition) {
            listOf(
                NewsFeedSourceEntity(
                    id = "feed_cn_ithome",
                    name = "IT之家",
                    feedUrl = "https://www.ithome.com/rss/",
                    categoryName = "TOP_STORIES",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_cn_36kr",
                    name = "36氪",
                    feedUrl = "https://36kr.com/feed",
                    categoryName = "BUSINESS",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_cn_sspai",
                    name = "少数派",
                    feedUrl = "https://sspai.com/feed",
                    categoryName = "TECH",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_cn_oschina",
                    name = "开源中国",
                    feedUrl = "https://www.oschina.net/news/rss",
                    categoryName = "TECH",
                    isEnabled = true,
                    isBuiltIn = true
                )
            )
        } else {
            listOf(
                NewsFeedSourceEntity(
                    id = "feed_bbc_top",
                    name = "BBC News",
                    feedUrl = "https://feeds.bbci.co.uk/news/rss.xml",
                    categoryName = "TOP_STORIES",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_npr_top",
                    name = "NPR News",
                    feedUrl = "https://feeds.npr.org/1001/rss.xml",
                    categoryName = "TOP_STORIES",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_google_top",
                    name = "Google News Top",
                    feedUrl = "https://news.google.com/rss?hl=en-US&gl=US&ceid=US:en",
                    categoryName = "TOP_STORIES",
                    isEnabled = false,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_bbc_tech",
                    name = "BBC Technology",
                    feedUrl = "https://feeds.bbci.co.uk/news/technology/rss.xml",
                    categoryName = "TECH",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_arstechnica",
                    name = "Ars Technica",
                    feedUrl = "https://feeds.arstechnica.com/arstechnica/index",
                    categoryName = "TECH",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_theverge",
                    name = "The Verge",
                    feedUrl = "https://www.theverge.com/rss/index.xml",
                    categoryName = "TECH",
                    isEnabled = false,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_hackernews",
                    name = "Hacker News",
                    feedUrl = "https://hnrss.org/frontpage",
                    categoryName = "TECH",
                    isEnabled = false,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_bbc_world",
                    name = "BBC World",
                    feedUrl = "https://feeds.bbci.co.uk/news/world/rss.xml",
                    categoryName = "WORLD",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_aljazeera",
                    name = "Al Jazeera",
                    feedUrl = "https://www.aljazeera.com/xml/rss/all.xml",
                    categoryName = "WORLD",
                    isEnabled = false,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_bbc_business",
                    name = "BBC Business",
                    feedUrl = "https://feeds.bbci.co.uk/news/business/rss.xml",
                    categoryName = "BUSINESS",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_cnbc",
                    name = "CNBC Top News",
                    feedUrl = "https://search.cnbc.com/rs/search/combinedcms/view.xml?partnerId=wrss01&id=100003114",
                    categoryName = "BUSINESS",
                    isEnabled = false,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_bbc_science",
                    name = "BBC Science",
                    feedUrl = "https://feeds.bbci.co.uk/news/science_and_environment/rss.xml",
                    categoryName = "SCIENCE",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_nasa",
                    name = "NASA Breaking News",
                    feedUrl = "https://www.nasa.gov/rss/dyn/breaking_news.rss",
                    categoryName = "SCIENCE",
                    isEnabled = false,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_bbc_sport",
                    name = "BBC Sport",
                    feedUrl = "https://feeds.bbci.co.uk/sport/rss.xml",
                    categoryName = "SPORTS",
                    isEnabled = true,
                    isBuiltIn = true
                ),
                NewsFeedSourceEntity(
                    id = "feed_espn",
                    name = "ESPN Headlines",
                    feedUrl = "https://www.espn.com/espn/rss/news",
                    categoryName = "SPORTS",
                    isEnabled = false,
                    isBuiltIn = true
                )
            )
        }

        val CHINA_SEARCH_ENGINES = listOf(
            SearchEngine("baidu", "百度 (Baidu)", "https://m.baidu.com/s?word={query}", false),
            SearchEngine("bing_cn", "必应 (Bing CN)", "https://cn.bing.com/search?q={query}", false),
            SearchEngine("sogou", "搜狗 (Sogou)", "https://m.sogou.com/web/searchList.jsp?keyword={query}", false),
            SearchEngine("so360", "360搜索", "https://m.so.com/s?q={query}", false),
            SearchEngine("bilibili", "哔哩哔哩", "https://m.bilibili.com/search?keyword={query}", false)
        )

        val GLOBAL_SEARCH_ENGINES = listOf(
            SearchEngine("google", "Google", "https://www.google.com/search?q={query}", false),
            SearchEngine("duckduckgo", "DuckDuckGo", "https://duckduckgo.com/?q={query}", false),
            SearchEngine("brave", "Brave Search", "https://search.brave.com/search?q={query}", false),
            SearchEngine("bing", "Bing", "https://www.bing.com/search?q={query}", false),
            SearchEngine("wikipedia", "Wikipedia", "https://en.wikipedia.org/w/index.php?search={query}", false)
        )

        val BUILT_IN_SEARCH_ENGINES: List<SearchEngine>
            get() = if (RegionDetector.isChinaMainland) {
                CHINA_SEARCH_ENGINES
            } else {
                GLOBAL_SEARCH_ENGINES
            }
    }
}
