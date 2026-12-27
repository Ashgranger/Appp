package com.fevro.browser.data

import android.content.Context
import android.os.Bundle
import android.util.Log
import com.fevro.browser.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyActivityPoint(
    val dateKey: String,
    val dayLabel: String,
    val sessions: Int
)

data class AppUsageMetrics(
    val firstInstalledAt: Long = 0L,
    val totalSessions: Int = 0,
    val activeDaysCount: Int = 0,
    val currentStreakDays: Int = 0,
    val last7Days: List<DailyActivityPoint> = emptyList(),
    val totalPagesVisited: Int = 0,
    val totalDownloadsStarted: Int = 0,
    val apkDownloadsStarted: Int = 0,
    val passwordsSavedCount: Int = 0,
    val autofillUsesCount: Int = 0,
    val firebaseAnalyticsActive: Boolean = false,
    val firebaseProjectId: String = DEFAULT_FIREBASE_PROJECT_ID
) {
    companion object {
        const val DEFAULT_FIREBASE_PROJECT_ID = "gen-lang-client-0651876307"
    }
}

/**
 * Tracks privacy-safe browser app usage & downloads:
 * - Global installs (`first_open`), Daily Active Users (`session_start` / `browser_daily_active`),
 *   and anonymized usage events (`page_visit`, `browser_search`, `tab_opened`, `tab_switched`,
 *   `feature_used`, `ads_blocked_milestone`, `browser_download`) via Firebase Analytics with zero sign-in.
 * - Local on-device stats (daily sessions, streak, 7-day chart, APK/file downloads, vault activity)
 *   for the in-app Usage & App Insights screen.
 * - Strictly excludes Incognito browsing and never logs URLs, hostnames, search terms, filenames, or credentials.
 */
class AppAnalyticsTracker(
    context: Context,
    private val sdkCollectionSyncSink: ((Boolean) -> Unit)? = null,
    private val eventSink: ((String, Bundle?) -> Unit)? = null
) {

    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val isBuildAnalyticsEnabled: Boolean = BuildConfig.FIREBASE_ANALYTICS_ENABLED

    private var lastOpenLoggedAtMillis: Long = 0L
    private var pendingBlockedMilestoneCount: Long = 0L
    @Volatile
    private var analyticsCollectionEnabled: Boolean = isBuildAnalyticsEnabled
    private var hasSyncedSdkCollectionState: Boolean = false

    @Volatile
    private var cachedFirebaseAnalytics: FirebaseAnalytics? = null

    @Volatile
    private var resolvedProjectId: String = AppUsageMetrics.DEFAULT_FIREBASE_PROJECT_ID

    init {
        resolveFirebaseAnalytics()
    }

    @Synchronized
    private fun resolveFirebaseAnalytics(): FirebaseAnalytics? {
        if (!isBuildAnalyticsEnabled) return null
        cachedFirebaseAnalytics?.let { return it }
        return runCatching {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                FirebaseApp.initializeApp(appContext)
            }
            val instance = FirebaseAnalytics.getInstance(appContext)
            instance.setAnalyticsCollectionEnabled(analyticsCollectionEnabled)
            resolvedProjectId = runCatching {
                FirebaseApp.getInstance().options.projectId?.takeIf { it.isNotBlank() }
            }.getOrNull() ?: AppUsageMetrics.DEFAULT_FIREBASE_PROJECT_ID
            cachedFirebaseAnalytics = instance
            instance
        }.onFailure { error ->
            Log.w(TAG, "Failed to initialize FirebaseAnalytics", error)
        }.getOrNull()
    }

    private val _metricsFlow = MutableStateFlow(loadMetrics(System.currentTimeMillis()))
    val metricsFlow: StateFlow<AppUsageMetrics> = _metricsFlow.asStateFlow()

    @Synchronized
    fun setAnalyticsCollectionEnabled(enabled: Boolean) {
        val effectiveEnabled = enabled && isBuildAnalyticsEnabled
        if (hasSyncedSdkCollectionState && analyticsCollectionEnabled == effectiveEnabled) return
        hasSyncedSdkCollectionState = true
        analyticsCollectionEnabled = effectiveEnabled
        if (isBuildAnalyticsEnabled) {
            sdkCollectionSyncSink?.invoke(effectiveEnabled)
            runCatching {
                resolveFirebaseAnalytics()?.setAnalyticsCollectionEnabled(effectiveEnabled)
            }.onFailure { error ->
                Log.w(TAG, "Failed to sync FirebaseAnalytics collection state", error)
            }
        }
        _metricsFlow.value = loadMetrics(System.currentTimeMillis())
    }

    @Synchronized
    fun recordAppOpen(nowMillis: Long = System.currentTimeMillis()) {
        lastOpenLoggedAtMillis = nowMillis
        val firstInstalled = prefs.getLong(KEY_FIRST_INSTALLED_AT, 0L).let { existing ->
            if (existing > 0L) existing else nowMillis
        }
        val totalSessions = prefs.getInt(KEY_TOTAL_SESSIONS, 0) + 1
        val todayKey = formatDateKey(nowMillis)

        val dailyMap = readDailyCounts().toMutableMap()
        dailyMap[todayKey] = (dailyMap[todayKey] ?: 0) + 1
        val prunedMap = pruneOldDays(dailyMap, maxDaysToKeep = 90)

        val lastDauLogged = prefs.getString(KEY_LAST_DAU_DATE, "")
        val shouldLogDailyActive = lastDauLogged != todayKey

        prefs.edit()
            .putLong(KEY_FIRST_INSTALLED_AT, firstInstalled)
            .putInt(KEY_TOTAL_SESSIONS, totalSessions)
            .putString(KEY_DAILY_COUNTS_JSON, serializeDailyCounts(prunedMap))
            .putString(KEY_LAST_DAU_DATE, todayKey)
            .apply()

        logFirebaseEvent(FirebaseAnalytics.Event.APP_OPEN)
        if (shouldLogDailyActive) {
            logFirebaseEvent(EVENT_DAILY_ACTIVE)
        }

        _metricsFlow.value = loadMetrics(nowMillis)
    }

    /**
     * Called when MainActivity returns to foreground so warm-process return sessions and
     * next-day Daily Active Users are accurately recorded in Firebase Analytics.
     */
    @Synchronized
    fun recordForegroundResume(nowMillis: Long = System.currentTimeMillis()) {
        val elapsedSinceLastOpen = nowMillis - lastOpenLoggedAtMillis
        val todayKey = formatDateKey(nowMillis)
        val lastDauLogged = prefs.getString(KEY_LAST_DAU_DATE, "")
        if (lastDauLogged != todayKey || elapsedSinceLastOpen >= FOREGROUND_SESSION_GAP_MS) {
            recordAppOpen(nowMillis)
        }
    }

    @Synchronized
    fun recordPageVisit(isIncognito: Boolean) {
        if (isIncognito) return
        val next = prefs.getInt(KEY_PAGES_VISITED, 0) + 1
        prefs.edit().putInt(KEY_PAGES_VISITED, next).apply()
        logFirebaseEvent(EVENT_PAGE_VISIT)
        _metricsFlow.value = loadMetrics(System.currentTimeMillis())
    }

    @Synchronized
    fun recordSearch(engineId: String, isIncognito: Boolean) {
        if (isIncognito) return
        if (containsPotentialPrivateData(engineId)) return
        val cleanEngine = sanitizeOptionToken(engineId, maxLength = 32)
        if (cleanEngine.isEmpty()) return
        val params = Bundle().apply {
            putString("engine", cleanEngine)
        }
        logFirebaseEvent(EVENT_BROWSER_SEARCH, params)
        if (!prefs.getBoolean(KEY_FIRST_SEARCH_COMPLETED, false)) {
            prefs.edit().putBoolean(KEY_FIRST_SEARCH_COMPLETED, true).apply()
            logFirebaseEvent(EVENT_FIRST_SEARCH_COMPLETED, params)
        }
    }

    /**
     * Records a privacy-safe categorized site load error (never logs URLs, hosts, or page text)
     * so we can spot real compatibility issues driving uninstalls.
     */
    @Synchronized
    fun recordSiteLoadError(
        errorCode: Int,
        description: String,
        isOffline: Boolean,
        canHttpFallback: Boolean,
        isIncognito: Boolean
    ) {
        if (isIncognito) return
        val category = categorizeLoadError(errorCode = errorCode, description = description, isOffline = isOffline)
        val params = Bundle().apply {
            putString("category", category)
            putString("http_fallback", if (canHttpFallback) "yes" else "no")
        }
        logFirebaseEvent(EVENT_SITE_LOAD_ERROR, params)
    }

    /**
     * Records anonymous context when users wipe browsing data or burn tabs so we can distinguish
     * routine cleanup from clearing data right after a broken page.
     */
    @Synchronized
    fun recordClearDataContext(
        source: String,
        hadRecentError: Boolean,
        sessionPages: Int,
        isIncognito: Boolean = false
    ) {
        if (isIncognito) return
        val cleanSource = sanitizeOptionToken(source, maxLength = 32).ifEmpty { "settings_clear" }
        val params = Bundle().apply {
            putString("source", cleanSource)
            putString("after_error", if (hadRecentError) "yes" else "no")
            putString("session_pages", bucketCount(sessionPages))
        }
        logFirebaseEvent(EVENT_CLEAR_DATA_CONTEXT, params)
    }

    @Synchronized
    fun recordTabOpened(isIncognito: Boolean, isPopupChild: Boolean) {
        if (isIncognito) return
        val params = Bundle().apply {
            putString("source", if (isPopupChild) "popup_link" else "manual")
        }
        logFirebaseEvent(EVENT_TAB_OPENED, params)
    }

    @Synchronized
    fun recordTabSwitched(source: String = "switcher", isIncognito: Boolean = false) {
        if (isIncognito) return
        if (containsPotentialPrivateData(source)) return
        val cleanSource = sanitizeOptionToken(source, maxLength = 32).ifEmpty { "switcher" }
        val params = Bundle().apply {
            putString("source", cleanSource)
        }
        logFirebaseEvent(EVENT_TAB_SWITCHED, params)
    }

    @Synchronized
    fun recordFeatureUsed(feature: String, isIncognito: Boolean = false) {
        if (isIncognito) return
        if (containsPotentialPrivateData(feature)) return
        val cleanFeature = sanitizeOptionToken(feature, maxLength = 36)
        if (cleanFeature.isEmpty()) return
        val params = Bundle().apply {
            putString("feature", cleanFeature)
        }
        logFirebaseEvent(EVENT_FEATURE_USED, params)
    }

    /**
     * Records which browser option was used (menu item, Advanced Tools item, Shield panel toggle,
     * toolbar shortcut, or search bar voice search). Strictly excludes incognito sessions
     * and never logs URLs, queries, filenames, or credentials.
     */
    @Synchronized
    fun recordOptionUsed(option: String, section: String = "menu", isIncognito: Boolean = false) {
        if (isIncognito) return
        if (containsPotentialPrivateData(option) || containsPotentialPrivateData(section)) return
        val cleanOption = sanitizeOptionToken(option, maxLength = 36)
        if (cleanOption.isEmpty()) return
        val cleanSection = sanitizeOptionToken(section, maxLength = 24).ifEmpty { "menu" }

        val counts = readOptionCounts().toMutableMap()
        val key = "$cleanSection:$cleanOption"
        if (counts.containsKey(key) || counts.size < MAX_TRACKED_OPTION_KEYS) {
            counts[key] = (counts[key] ?: 0) + 1
            prefs.edit()
                .putString(KEY_OPTION_COUNTS_JSON, serializeOptionCounts(counts))
                .apply()
        }

        val params = Bundle().apply {
            putString("option", cleanOption)
            putString("section", cleanSection)
        }
        logFirebaseEvent(EVENT_OPTION_USED, params)
    }

    @Synchronized
    fun getOptionUsageCounts(): Map<String, Int> {
        return readOptionCounts()
            .entries
            .sortedByDescending { it.value }
            .associate { it.key to it.value }
    }

    @Synchronized
    fun recordScreenView(screenName: String, isIncognito: Boolean = false) {
        if (isIncognito) return
        if (containsPotentialPrivateData(screenName)) return
        val cleanName = sanitizeOptionToken(screenName, maxLength = 40)
        if (cleanName.isBlank()) return
        val params = Bundle().apply {
            putString(FirebaseAnalytics.Param.SCREEN_NAME, cleanName)
            putString(FirebaseAnalytics.Param.SCREEN_CLASS, "MainActivity")
        }
        logFirebaseEvent(FirebaseAnalytics.Event.SCREEN_VIEW, params)
    }

    @Synchronized
    fun recordAdsBlocked(increment: Long, isIncognito: Boolean = false) {
        if (isIncognito || increment <= 0L) return
        pendingBlockedMilestoneCount += increment
        if (pendingBlockedMilestoneCount >= ADS_BLOCKED_MILESTONE_BATCH) {
            val reported = pendingBlockedMilestoneCount
            pendingBlockedMilestoneCount = 0L
            val params = Bundle().apply {
                putLong("blocked_count", reported)
            }
            logFirebaseEvent(EVENT_ADS_BLOCKED_MILESTONE, params)
        }
    }

    @Synchronized
    fun recordDownloadStarted(
        fileName: String,
        mimeType: String,
        isApk: Boolean,
        isIncognito: Boolean = false
    ) {
        if (isIncognito) return
        val nextTotal = prefs.getInt(KEY_DOWNLOADS_STARTED, 0) + 1
        val nextApk = prefs.getInt(KEY_APK_DOWNLOADS_STARTED, 0) + if (isApk) 1 else 0
        prefs.edit()
            .putInt(KEY_DOWNLOADS_STARTED, nextTotal)
            .putInt(KEY_APK_DOWNLOADS_STARTED, nextApk)
            .apply()

        val params = Bundle().apply {
            putLong("is_apk", if (isApk) 1L else 0L)
        }
        logFirebaseEvent(EVENT_BROWSER_DOWNLOAD, params)
        _metricsFlow.value = loadMetrics(System.currentTimeMillis())
    }

    @Synchronized
    fun recordPasswordSaved(isIncognito: Boolean = false) {
        if (isIncognito) return
        val next = prefs.getInt(KEY_PASSWORDS_SAVED, 0) + 1
        prefs.edit().putInt(KEY_PASSWORDS_SAVED, next).apply()
        logFirebaseEvent(EVENT_PASSWORD_SAVED)
        _metricsFlow.value = loadMetrics(System.currentTimeMillis())
    }

    @Synchronized
    fun recordPasswordAutofilled(isIncognito: Boolean = false) {
        if (isIncognito) return
        val next = prefs.getInt(KEY_AUTOFILL_USES, 0) + 1
        prefs.edit().putInt(KEY_AUTOFILL_USES, next).apply()
        logFirebaseEvent(EVENT_PASSWORD_AUTOFILLED)
        _metricsFlow.value = loadMetrics(System.currentTimeMillis())
    }

    @Synchronized
    fun recordCrashEvent(kind: String, didCrash: Boolean = true) {
        if (containsPotentialPrivateData(kind)) return
        val cleanKind = sanitizeOptionToken(kind, maxLength = 24).ifEmpty { "unknown" }
        val params = Bundle().apply {
            putString("kind", cleanKind)
            putString("did_crash", if (didCrash) "true" else "false")
        }
        logFirebaseEvent(EVENT_APP_CRASH, params)
    }

    @Synchronized
    fun recordExternalLinkEvent(outcome: String, scheme: String) {
        if (containsPotentialPrivateData(outcome) || containsPotentialPrivateData(scheme)) return
        val cleanOutcome = sanitizeOptionToken(outcome, maxLength = 24).ifEmpty { "unknown" }
        val cleanScheme = sanitizeOptionToken(scheme, maxLength = 24).ifEmpty { "other" }
        val params = Bundle().apply {
            putString("outcome", cleanOutcome)
            putString("scheme", cleanScheme)
        }
        logFirebaseEvent(EVENT_EXTERNAL_LINK, params)
    }

    @Synchronized
    fun recordOnboardingEvent(action: String) {
        if (containsPotentialPrivateData(action)) return
        val cleanAction = sanitizeOptionToken(action, maxLength = 24).ifEmpty { "completed" }
        val params = Bundle().apply {
            putString("action", cleanAction)
        }
        logFirebaseEvent(EVENT_ONBOARDING, params)
    }

    @Synchronized
    fun resetLocalStats(nowMillis: Long = System.currentTimeMillis()) {
        pendingBlockedMilestoneCount = 0L
        val preservedInstall = prefs.getLong(KEY_FIRST_INSTALLED_AT, 0L).let {
            if (it > 0L) it else nowMillis
        }
        prefs.edit()
            .clear()
            .putLong(KEY_FIRST_INSTALLED_AT, preservedInstall)
            .apply()
        _metricsFlow.value = loadMetrics(nowMillis)
    }

    private fun logFirebaseEvent(name: String, params: Bundle? = null) {
        if (!isBuildAnalyticsEnabled || !analyticsCollectionEnabled) return
        eventSink?.invoke(name, params)
        runCatching {
            resolveFirebaseAnalytics()?.logEvent(name, params)
        }.onFailure { error ->
            Log.w(TAG, "Failed to log Firebase event '$name'", error)
        }
    }

    private fun loadMetrics(nowMillis: Long): AppUsageMetrics {
        val firstInstalled = prefs.getLong(KEY_FIRST_INSTALLED_AT, 0L)
        val totalSessions = prefs.getInt(KEY_TOTAL_SESSIONS, 0)
        val dailyMap = readDailyCounts()
        val activeDays = dailyMap.count { it.value > 0 }
        val streak = computeStreakDays(dailyMap, nowMillis)
        val last7 = buildLast7Days(dailyMap, nowMillis)

        return AppUsageMetrics(
            firstInstalledAt = firstInstalled,
            totalSessions = totalSessions,
            activeDaysCount = activeDays,
            currentStreakDays = streak,
            last7Days = last7,
            totalPagesVisited = prefs.getInt(KEY_PAGES_VISITED, 0),
            totalDownloadsStarted = prefs.getInt(KEY_DOWNLOADS_STARTED, 0),
            apkDownloadsStarted = prefs.getInt(KEY_APK_DOWNLOADS_STARTED, 0),
            passwordsSavedCount = prefs.getInt(KEY_PASSWORDS_SAVED, 0),
            autofillUsesCount = prefs.getInt(KEY_AUTOFILL_USES, 0),
            firebaseAnalyticsActive = isBuildAnalyticsEnabled && cachedFirebaseAnalytics != null && analyticsCollectionEnabled,
            firebaseProjectId = resolvedProjectId
        )
    }

    private fun readDailyCounts(): Map<String, Int> {
        val raw = prefs.getString(KEY_DAILY_COUNTS_JSON, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val count = obj.optInt(key, 0)
                if (count > 0) result[key] = count
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun serializeDailyCounts(map: Map<String, Int>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> if (v > 0) obj.put(k, v) }
        return obj.toString()
    }

    private fun readOptionCounts(): Map<String, Int> {
        val raw = prefs.getString(KEY_OPTION_COUNTS_JSON, null) ?: return emptyMap()
        return runCatching {
            val obj = JSONObject(raw)
            val result = LinkedHashMap<String, Int>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val count = obj.optInt(key, 0)
                if (count > 0) result[key] = count
            }
            result
        }.getOrDefault(emptyMap())
    }

    private fun serializeOptionCounts(map: Map<String, Int>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> if (v > 0) obj.put(k, v) }
        return obj.toString()
    }

    private fun sanitizeOptionToken(raw: String, maxLength: Int): String {
        return raw.trim()
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9_]+"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .take(maxLength)
            .trimEnd('_')
    }

    /**
     * Defense-in-depth check ensuring URLs, emails, query strings, or file paths can never be
     * passed as an analytics event parameter.
     */
    private fun containsPotentialPrivateData(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return true
        return trimmed.contains("://") ||
            trimmed.contains('@') ||
            trimmed.contains('?') ||
            trimmed.contains('&') ||
            trimmed.contains('/') ||
            trimmed.contains('\\')
    }

    private fun pruneOldDays(map: Map<String, Int>, maxDaysToKeep: Int): Map<String, Int> {
        if (map.size <= maxDaysToKeep) return map
        return map.entries
            .sortedByDescending { it.key }
            .take(maxDaysToKeep)
            .associate { it.key to it.value }
    }

    private fun computeStreakDays(counts: Map<String, Int>, nowMillis: Long): Int {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val todayKey = formatDateKey(cal.timeInMillis)
        if ((counts[todayKey] ?: 0) <= 0) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        var streak = 0
        while (streak < 365) {
            val key = formatDateKey(cal.timeInMillis)
            if ((counts[key] ?: 0) > 0) {
                streak++
                cal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
        }
        return streak
    }

    private fun buildLast7Days(counts: Map<String, Int>, nowMillis: Long): List<DailyActivityPoint> {
        val dayLabelFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val result = mutableListOf<DailyActivityPoint>()
        for (offset in 6 downTo 0) {
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val key = formatDateKey(cal.timeInMillis)
            val label = dayLabelFmt.format(Date(cal.timeInMillis))
            result.add(
                DailyActivityPoint(
                    dateKey = key,
                    dayLabel = label,
                    sessions = counts[key] ?: 0
                )
            )
        }
        return result
    }

    private fun formatDateKey(millis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return fmt.format(Date(millis))
    }

    companion object {
        private const val TAG = "FevroAnalytics"
        private const val PREFS_NAME = "browser_usage_analytics_v1"
        private const val KEY_FIRST_INSTALLED_AT = "first_installed_at"
        private const val KEY_TOTAL_SESSIONS = "total_sessions"
        private const val KEY_DAILY_COUNTS_JSON = "daily_counts_json"
        private const val KEY_LAST_DAU_DATE = "last_dau_date"
        private const val KEY_PAGES_VISITED = "pages_visited"
        private const val KEY_DOWNLOADS_STARTED = "downloads_started"
        private const val KEY_APK_DOWNLOADS_STARTED = "apk_downloads_started"
        private const val KEY_PASSWORDS_SAVED = "passwords_saved"
        private const val KEY_AUTOFILL_USES = "autofill_uses"
        private const val KEY_FIRST_SEARCH_COMPLETED = "first_search_completed"
        private const val KEY_OPTION_COUNTS_JSON = "option_counts_json"
        private const val MAX_TRACKED_OPTION_KEYS = 200

        private const val FOREGROUND_SESSION_GAP_MS = 60_000L
        private const val ADS_BLOCKED_MILESTONE_BATCH = 10L

        private const val EVENT_DAILY_ACTIVE = "browser_daily_active"
        private const val EVENT_PAGE_VISIT = "page_visit"
        private const val EVENT_BROWSER_SEARCH = "browser_search"
        private const val EVENT_FIRST_SEARCH_COMPLETED = "first_search_completed"
        private const val EVENT_SITE_LOAD_ERROR = "site_load_error"
        private const val EVENT_CLEAR_DATA_CONTEXT = "clear_data_context"
        private const val EVENT_TAB_OPENED = "tab_opened"
        private const val EVENT_TAB_SWITCHED = "tab_switched"
        private const val EVENT_FEATURE_USED = "feature_used"
        private const val EVENT_OPTION_USED = "option_used"
        private const val EVENT_ADS_BLOCKED_MILESTONE = "ads_blocked_milestone"
        private const val EVENT_BROWSER_DOWNLOAD = "browser_download"
        private const val EVENT_PASSWORD_SAVED = "password_saved"
        private const val EVENT_PASSWORD_AUTOFILLED = "password_autofilled"
        private const val EVENT_APP_CRASH = "app_crash_captured"
        private const val EVENT_EXTERNAL_LINK = "external_link_action"
        private const val EVENT_ONBOARDING = "onboarding_funnel"

        /**
         * Maps raw Android WebView error codes and descriptions into a small privacy-safe bucket.
         */
        fun categorizeLoadError(errorCode: Int, description: String, isOffline: Boolean): String {
            if (isOffline) return "offline"
            val lower = description.lowercase(Locale.US)
            return when {
                lower.contains("ssl") || lower.contains("cert") || errorCode == -11 -> "ssl"
                lower.contains("name_not_resolved") || lower.contains("host") || errorCode == -2 -> "dns"
                lower.contains("timed_out") || lower.contains("timeout") || errorCode == -8 -> "timeout"
                lower.contains("connection_refused") || lower.contains("connect") || errorCode == -6 -> "connection"
                lower.contains("redirect") || errorCode == -9 -> "redirects"
                lower.contains("unsupported_scheme") || errorCode == -10 -> "scheme"
                else -> "other"
            }
        }

        fun bucketCount(count: Int): String = when {
            count <= 0 -> "0"
            count <= 3 -> "1_3"
            count <= 10 -> "4_10"
            else -> "11_plus"
        }
    }
}
