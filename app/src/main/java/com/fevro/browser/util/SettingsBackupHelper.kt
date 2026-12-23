package com.fevro.browser.util

import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.DarkWebpageMode
import com.fevro.browser.data.DownloadDuplicatePolicy
import com.fevro.browser.data.FilterUpdateCadence
import com.fevro.browser.data.ImageLoadingPolicy
import com.fevro.browser.data.MixedContentPolicy
import com.fevro.browser.data.NewsCardStyle
import com.fevro.browser.data.OmniboxPosition
import com.fevro.browser.data.PrivacyLevel
import com.fevro.browser.data.ReaderFontChoice
import com.fevro.browser.data.ReaderLineSpacing
import com.fevro.browser.data.ReaderPaperTheme
import com.fevro.browser.data.SecureDnsProvider
import com.fevro.browser.data.ShortcutTileShape
import com.fevro.browser.data.ShortcutTileStyle
import com.fevro.browser.data.StartPageStyle
import com.fevro.browser.data.StartPageWallpaper
import com.fevro.browser.data.StartupBehavior
import com.fevro.browser.data.TabAutoArchivePeriod
import com.fevro.browser.data.TabLayoutMode
import com.fevro.browser.data.TabOpenPosition
import com.fevro.browser.data.ThemeMode
import com.fevro.browser.data.ToolbarShortcutAction
import com.fevro.browser.data.UserAgentProfile
import com.fevro.browser.localization.AppLanguage
import com.fevro.browser.ui.theme.AccentPreset
import org.json.JSONArray
import org.json.JSONObject

/**
 * Pure-Kotlin versioned JSON serializer/deserializer for Fevro Browser settings backup & restore.
 * Never exports passwords, cookies, or browsing history — strictly configuration preferences.
 * Validates URL fields and bounds all integers/strings on import.
 */
object SettingsBackupHelper {

    const val SCHEMA_VERSION = 1
    const val MAX_BACKUP_BYTES = 512 * 1024 // 512 KB cap

    fun exportToJson(prefs: BrowserPreferencesState): String {
        val root = JSONObject().apply {
            put("app", "Fevro Browser")
            put("schemaVersion", SCHEMA_VERSION)
            put("exportedAtMs", System.currentTimeMillis())
            put("settings", JSONObject().apply {
                put("appLanguageTag", prefs.appLanguageTag)
                put("themeMode", prefs.themeMode.name)
                put("useDynamicColor", prefs.useDynamicColor)
                put("accentPreset", prefs.accentPreset.name)
                put("startPageWallpaper", if (prefs.startPageWallpaper == StartPageWallpaper.CUSTOM) StartPageWallpaper.NONE.name else prefs.startPageWallpaper.name)
                put("wallpaperDimAmount", prefs.wallpaperDimAmount)
                put("wallpaperBlurAmount", prefs.wallpaperBlurAmount)
                put("darkWebpageMode", prefs.darkWebpageMode.name)
                put("startPageShowHero", prefs.startPageShowHero)
                put("startPageShowStats", prefs.startPageShowStats)
                put("startPageShowShortcuts", prefs.startPageShowShortcuts)
                put("startPageShowMostVisited", prefs.startPageShowMostVisited)
                put("startPageShowNews", prefs.startPageShowNews)
                put("newsCardStyle", prefs.newsCardStyle.name)
                put("newsShowThumbnails", prefs.newsShowThumbnails)
                put("newsDisabledCategories", JSONArray(prefs.newsDisabledCategories.toList()))
                put("newsMutedSources", JSONArray(prefs.newsMutedSources.toList()))
                put("newsMutedKeywords", JSONArray(prefs.newsMutedKeywords.toList()))
                put("speedDialColumns", prefs.speedDialColumns)
                put("startPageStyle", prefs.startPageStyle.name)
                put("shortcutTileShape", prefs.shortcutTileShape.name)
                put("shortcutTileStyle", prefs.shortcutTileStyle.name)
                put("showShortcutLabels", prefs.showShortcutLabels)
                put("customHomepageUrl", prefs.customHomepageUrl)
                put("omniboxPosition", prefs.omniboxPosition.name)
                put("autoHideToolbarOnScroll", prefs.autoHideToolbarOnScroll)
                put("swipeTabsEnabled", prefs.swipeTabsEnabled)
                put("swipeUpUrlBarForTabs", prefs.swipeUpUrlBarForTabs)
                put("swipeNavigateEnabled", prefs.swipeNavigateEnabled)
                put("pullToRefreshEnabled", prefs.pullToRefreshEnabled)
                put("tabLayoutMode", prefs.tabLayoutMode.name)
                put("tabOpenPosition", prefs.tabOpenPosition.name)
                put("tabAutoArchivePeriod", prefs.tabAutoArchivePeriod.name)
                put("toolbarQuickAction1", prefs.toolbarQuickAction1.name)
                put("toolbarQuickAction2", prefs.toolbarQuickAction2.name)
                put("turboModeEnabled", prefs.turboModeEnabled)
                put("imageLoadingPolicy", prefs.imageLoadingPolicy.name)
                put("cssPerfOptimizationEnabled", prefs.cssPerfOptimizationEnabled)
                put("webCacheMode", prefs.webCacheMode.name)
                put("javaScriptEnabled", prefs.javaScriptEnabled)
                put("defaultTextZoomPercent", prefs.defaultTextZoomPercent)
                put("forceDarkWebPages", prefs.forceDarkWebPages)
                put("defaultDesktopMode", prefs.defaultDesktopMode)
                put("userAgentProfile", prefs.userAgentProfile.name)
                put("customUserAgent", prefs.customUserAgent)
                put("eyeCareFilterEnabled", prefs.eyeCareFilterEnabled)
                put("eyeCareWarmthPercent", prefs.eyeCareWarmthPercent)
                put("shieldEnabledGlobally", prefs.shieldEnabledGlobally)
                put("cosmeticBlockingEnabled", prefs.cosmeticBlockingEnabled)
                put("stripTrackingParamsEnabled", prefs.stripTrackingParamsEnabled)
                put("blockPopupsAndRedirects", prefs.blockPopupsAndRedirects)
                put("blockAds", prefs.blockAds)
                put("blockTrackers", prefs.blockTrackers)
                put("blockSocial", prefs.blockSocial)
                put("blockAnnoyances", prefs.blockAnnoyances)
                put("filterUpdateCadence", prefs.filterUpdateCadence.name)
                put("filterUpdateWifiOnly", prefs.filterUpdateWifiOnly)
                put("privacyLevel", prefs.privacyLevel.name)
                put("safeBrowsingWarningsEnabled", prefs.safeBrowsingWarningsEnabled)
                put("httpsOnlyMode", prefs.httpsOnlyMode)
                put("blockThirdPartyCookies", prefs.blockThirdPartyCookies)
                put("sendDoNotTrack", prefs.sendDoNotTrack)
                put("sendGlobalPrivacyControl", prefs.sendGlobalPrivacyControl)
                put("clearHistoryOnExit", prefs.clearHistoryOnExit)
                put("clearCacheOnExit", prefs.clearCacheOnExit)
                put("clearCookiesOnExit", prefs.clearCookiesOnExit)
                put("defaultSearchEngineId", prefs.defaultSearchEngineId)
                put("searchSuggestionsEnabled", prefs.searchSuggestionsEnabled)
                put("searchBangsEnabled", prefs.searchBangsEnabled)
                put("passwordManagerEnabled", prefs.passwordManagerEnabled)
                put("autoPromptSavePasswords", prefs.autoPromptSavePasswords)
                put("downloadWifiOnly", prefs.downloadWifiOnly)
                put("maxConcurrentDownloads", prefs.maxConcurrentDownloads)
                put("autoRetryDownloads", prefs.autoRetryDownloads)
                put("askBeforeDownloading", prefs.askBeforeDownloading)
                put("downloadDuplicatePolicy", prefs.downloadDuplicatePolicy.name)
                put("domStorageEnabled", prefs.domStorageEnabled)
                put("allowGeolocationGlobally", prefs.allowGeolocationGlobally)
                put("requireUserGestureForMedia", prefs.requireUserGestureForMedia)
                put("mixedContentPolicy", prefs.mixedContentPolicy.name)
                put("openLinksInExternalApps", prefs.openLinksInExternalApps)
                put("supportPinchZoom", prefs.supportPinchZoom)
                put("forceEnableZoom", prefs.forceEnableZoom)
                put("secureDnsProvider", prefs.secureDnsProvider.name)
                put("customDnsUrl", prefs.customDnsUrl)
                put("startupBehavior", prefs.startupBehavior.name)
                put("openLinksInBackground", prefs.openLinksInBackground)
                put("confirmCloseAllTabs", prefs.confirmCloseAllTabs)
                put("enableWebRtcProtection", prefs.enableWebRtcProtection)
                put("enableAntiFingerprinting", prefs.enableAntiFingerprinting)
                put("saveFormAutofill", prefs.saveFormAutofill)
                put("hardwareAcceleration", prefs.hardwareAcceleration)
                put("analyticsEnabled", prefs.analyticsEnabled)
                put("crashReportingEnabled", prefs.crashReportingEnabled)
                put("autoSendCrashReports", prefs.autoSendCrashReports)
                put("backgroundAudioEnabled", prefs.backgroundAudioEnabled)
                put("readerFontSizeSp", prefs.readerFontSizeSp)
                put("readerPaperTheme", prefs.readerPaperTheme.name)
                put("readerFontChoice", prefs.readerFontChoice.name)
                put("readerLineSpacing", prefs.readerLineSpacing.name)
                put("readerBionicReadingEnabled", prefs.readerBionicReadingEnabled)
                put("keepScreenOnInReader", prefs.keepScreenOnInReader)
                put("quickScrollButtonsEnabled", prefs.quickScrollButtonsEnabled)
                put("volumeKeyScrollEnabled", prefs.volumeKeyScrollEnabled)
                put("blockIncognitoScreenshots", prefs.blockIncognitoScreenshots)
            })
        }
        return root.toString(2)
    }

    /**
     * Parses a backup JSON string and overlays valid fields onto [current].
     * Returns null if the JSON is malformed or not a Fevro settings backup.
     */
    fun importFromJson(
        rawJson: String,
        current: BrowserPreferencesState
    ): BrowserPreferencesState? {
        if (rawJson.length > MAX_BACKUP_BYTES) return null
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return null
        val obj = root.optJSONObject("settings") ?: return null
        if (root.optInt("schemaVersion", 0) <= 0) return null

        fun <T : Enum<T>> optEnum(key: String, fallback: T, parser: (String) -> T): T {
            val raw = obj.optString(key, "")
            if (raw.isBlank()) return fallback
            return runCatching { parser(raw) }.getOrDefault(fallback)
        }

        fun optStringSet(key: String, fallback: Set<String>, maxItems: Int = 200): Set<String> {
            val arr = obj.optJSONArray(key) ?: return fallback
            val out = LinkedHashSet<String>()
            val cap = minOf(arr.length(), maxItems)
            for (i in 0 until cap) {
                val item = arr.optString(i, "").trim().take(120)
                if (item.isNotEmpty()) out.add(item)
            }
            return out
        }

        fun sanitizeSafeHttpUrl(raw: String, httpsOnly: Boolean): String {
            val trimmed = raw.trim().take(512)
            if (trimmed.isEmpty()) return ""
            val lower = trimmed.lowercase()
            val ok = if (httpsOnly) lower.startsWith("https://")
            else lower.startsWith("https://") || lower.startsWith("http://")
            return if (ok) trimmed else ""
        }

        val parsedWallpaper = optEnum("startPageWallpaper", current.startPageWallpaper, StartPageWallpaper::valueOf)
        val safeWallpaper = if (parsedWallpaper == StartPageWallpaper.CUSTOM) StartPageWallpaper.NONE else parsedWallpaper

        return current.copy(
            appLanguageTag = AppLanguage.fromTag(obj.optString("appLanguageTag", current.appLanguageTag)).tag,
            themeMode = optEnum("themeMode", current.themeMode, ThemeMode::valueOf),
            useDynamicColor = obj.optBoolean("useDynamicColor", current.useDynamicColor),
            accentPreset = optEnum("accentPreset", current.accentPreset, AccentPreset::valueOf),
            startPageWallpaper = safeWallpaper,
            wallpaperDimAmount = obj.optInt("wallpaperDimAmount", current.wallpaperDimAmount).coerceIn(0, 80),
            wallpaperBlurAmount = obj.optInt("wallpaperBlurAmount", current.wallpaperBlurAmount).coerceIn(0, 24),
            darkWebpageMode = optEnum("darkWebpageMode", current.darkWebpageMode, DarkWebpageMode::valueOf),
            startPageShowHero = obj.optBoolean("startPageShowHero", current.startPageShowHero),
            startPageShowStats = obj.optBoolean("startPageShowStats", current.startPageShowStats),
            startPageShowShortcuts = obj.optBoolean("startPageShowShortcuts", current.startPageShowShortcuts),
            startPageShowMostVisited = obj.optBoolean("startPageShowMostVisited", current.startPageShowMostVisited),
            startPageShowNews = obj.optBoolean("startPageShowNews", current.startPageShowNews),
            newsCardStyle = optEnum("newsCardStyle", current.newsCardStyle, NewsCardStyle::valueOf),
            newsShowThumbnails = obj.optBoolean("newsShowThumbnails", current.newsShowThumbnails),
            newsDisabledCategories = optStringSet("newsDisabledCategories", current.newsDisabledCategories),
            newsMutedSources = optStringSet("newsMutedSources", current.newsMutedSources),
            newsMutedKeywords = optStringSet("newsMutedKeywords", current.newsMutedKeywords),
            speedDialColumns = obj.optInt("speedDialColumns", current.speedDialColumns).coerceIn(3, 5),
            startPageStyle = optEnum("startPageStyle", current.startPageStyle, StartPageStyle::valueOf),
            shortcutTileShape = optEnum("shortcutTileShape", current.shortcutTileShape, ShortcutTileShape::valueOf),
            shortcutTileStyle = optEnum("shortcutTileStyle", current.shortcutTileStyle, ShortcutTileStyle::valueOf),
            showShortcutLabels = obj.optBoolean("showShortcutLabels", current.showShortcutLabels),
            customHomepageUrl = sanitizeSafeHttpUrl(obj.optString("customHomepageUrl", current.customHomepageUrl), httpsOnly = false),
            omniboxPosition = optEnum("omniboxPosition", current.omniboxPosition, OmniboxPosition::valueOf),
            autoHideToolbarOnScroll = obj.optBoolean("autoHideToolbarOnScroll", current.autoHideToolbarOnScroll),
            swipeTabsEnabled = obj.optBoolean("swipeTabsEnabled", current.swipeTabsEnabled),
            swipeUpUrlBarForTabs = obj.optBoolean("swipeUpUrlBarForTabs", current.swipeUpUrlBarForTabs),
            swipeNavigateEnabled = obj.optBoolean("swipeNavigateEnabled", current.swipeNavigateEnabled),
            pullToRefreshEnabled = obj.optBoolean("pullToRefreshEnabled", current.pullToRefreshEnabled),
            tabLayoutMode = optEnum("tabLayoutMode", current.tabLayoutMode, TabLayoutMode::valueOf),
            tabOpenPosition = optEnum("tabOpenPosition", current.tabOpenPosition, TabOpenPosition::valueOf),
            tabAutoArchivePeriod = optEnum("tabAutoArchivePeriod", current.tabAutoArchivePeriod, TabAutoArchivePeriod::valueOf),
            toolbarQuickAction1 = optEnum("toolbarQuickAction1", current.toolbarQuickAction1, ToolbarShortcutAction::valueOf),
            toolbarQuickAction2 = optEnum("toolbarQuickAction2", current.toolbarQuickAction2, ToolbarShortcutAction::valueOf),
            turboModeEnabled = obj.optBoolean("turboModeEnabled", current.turboModeEnabled),
            imageLoadingPolicy = optEnum("imageLoadingPolicy", current.imageLoadingPolicy, ImageLoadingPolicy::valueOf),
            cssPerfOptimizationEnabled = obj.optBoolean("cssPerfOptimizationEnabled", current.cssPerfOptimizationEnabled),
            webCacheMode = optEnum("webCacheMode", current.webCacheMode, com.fevro.browser.data.WebCacheMode::valueOf),
            javaScriptEnabled = obj.optBoolean("javaScriptEnabled", current.javaScriptEnabled),
            defaultTextZoomPercent = obj.optInt("defaultTextZoomPercent", current.defaultTextZoomPercent).coerceIn(50, 200),
            forceDarkWebPages = obj.optBoolean("forceDarkWebPages", current.forceDarkWebPages),
            defaultDesktopMode = obj.optBoolean("defaultDesktopMode", current.defaultDesktopMode),
            userAgentProfile = optEnum("userAgentProfile", current.userAgentProfile, UserAgentProfile::valueOf),
            customUserAgent = obj.optString("customUserAgent", current.customUserAgent).replace(Regex("[\\r\\n]"), "").trim().take(512),
            eyeCareFilterEnabled = obj.optBoolean("eyeCareFilterEnabled", current.eyeCareFilterEnabled),
            eyeCareWarmthPercent = obj.optInt("eyeCareWarmthPercent", current.eyeCareWarmthPercent).coerceIn(10, 60),
            shieldEnabledGlobally = obj.optBoolean("shieldEnabledGlobally", current.shieldEnabledGlobally),
            cosmeticBlockingEnabled = obj.optBoolean("cosmeticBlockingEnabled", current.cosmeticBlockingEnabled),
            stripTrackingParamsEnabled = obj.optBoolean("stripTrackingParamsEnabled", current.stripTrackingParamsEnabled),
            blockPopupsAndRedirects = obj.optBoolean("blockPopupsAndRedirects", current.blockPopupsAndRedirects),
            blockAds = obj.optBoolean("blockAds", current.blockAds),
            blockTrackers = obj.optBoolean("blockTrackers", current.blockTrackers),
            blockSocial = obj.optBoolean("blockSocial", current.blockSocial),
            blockAnnoyances = obj.optBoolean("blockAnnoyances", current.blockAnnoyances),
            filterUpdateCadence = optEnum("filterUpdateCadence", current.filterUpdateCadence, FilterUpdateCadence::valueOf),
            filterUpdateWifiOnly = obj.optBoolean("filterUpdateWifiOnly", current.filterUpdateWifiOnly),
            privacyLevel = optEnum("privacyLevel", current.privacyLevel, PrivacyLevel::valueOf),
            safeBrowsingWarningsEnabled = obj.optBoolean("safeBrowsingWarningsEnabled", current.safeBrowsingWarningsEnabled),
            httpsOnlyMode = obj.optBoolean("httpsOnlyMode", current.httpsOnlyMode),
            blockThirdPartyCookies = obj.optBoolean("blockThirdPartyCookies", current.blockThirdPartyCookies),
            sendDoNotTrack = obj.optBoolean("sendDoNotTrack", current.sendDoNotTrack),
            sendGlobalPrivacyControl = obj.optBoolean("sendGlobalPrivacyControl", current.sendGlobalPrivacyControl),
            clearHistoryOnExit = obj.optBoolean("clearHistoryOnExit", current.clearHistoryOnExit),
            clearCacheOnExit = obj.optBoolean("clearCacheOnExit", current.clearCacheOnExit),
            clearCookiesOnExit = obj.optBoolean("clearCookiesOnExit", current.clearCookiesOnExit),
            defaultSearchEngineId = obj.optString("defaultSearchEngineId", current.defaultSearchEngineId).trim().take(64).ifBlank { current.defaultSearchEngineId },
            searchSuggestionsEnabled = obj.optBoolean("searchSuggestionsEnabled", current.searchSuggestionsEnabled),
            searchBangsEnabled = obj.optBoolean("searchBangsEnabled", current.searchBangsEnabled),
            passwordManagerEnabled = obj.optBoolean("passwordManagerEnabled", current.passwordManagerEnabled),
            autoPromptSavePasswords = obj.optBoolean("autoPromptSavePasswords", current.autoPromptSavePasswords),
            downloadWifiOnly = obj.optBoolean("downloadWifiOnly", current.downloadWifiOnly),
            maxConcurrentDownloads = obj.optInt("maxConcurrentDownloads", current.maxConcurrentDownloads).coerceIn(1, 5),
            autoRetryDownloads = obj.optBoolean("autoRetryDownloads", current.autoRetryDownloads),
            askBeforeDownloading = obj.optBoolean("askBeforeDownloading", current.askBeforeDownloading),
            downloadDuplicatePolicy = optEnum("downloadDuplicatePolicy", current.downloadDuplicatePolicy, DownloadDuplicatePolicy::valueOf),
            domStorageEnabled = obj.optBoolean("domStorageEnabled", current.domStorageEnabled),
            allowGeolocationGlobally = obj.optBoolean("allowGeolocationGlobally", current.allowGeolocationGlobally),
            requireUserGestureForMedia = obj.optBoolean("requireUserGestureForMedia", current.requireUserGestureForMedia),
            mixedContentPolicy = optEnum("mixedContentPolicy", current.mixedContentPolicy, MixedContentPolicy::valueOf),
            openLinksInExternalApps = obj.optBoolean("openLinksInExternalApps", current.openLinksInExternalApps),
            supportPinchZoom = obj.optBoolean("supportPinchZoom", current.supportPinchZoom),
            forceEnableZoom = obj.optBoolean("forceEnableZoom", current.forceEnableZoom),
            secureDnsProvider = optEnum("secureDnsProvider", current.secureDnsProvider, SecureDnsProvider::valueOf),
            customDnsUrl = sanitizeSafeHttpUrl(obj.optString("customDnsUrl", current.customDnsUrl), httpsOnly = true),
            startupBehavior = optEnum("startupBehavior", current.startupBehavior, StartupBehavior::valueOf),
            openLinksInBackground = obj.optBoolean("openLinksInBackground", current.openLinksInBackground),
            confirmCloseAllTabs = obj.optBoolean("confirmCloseAllTabs", current.confirmCloseAllTabs),
            enableWebRtcProtection = obj.optBoolean("enableWebRtcProtection", current.enableWebRtcProtection),
            enableAntiFingerprinting = obj.optBoolean("enableAntiFingerprinting", current.enableAntiFingerprinting),
            saveFormAutofill = obj.optBoolean("saveFormAutofill", current.saveFormAutofill),
            hardwareAcceleration = obj.optBoolean("hardwareAcceleration", current.hardwareAcceleration),
            analyticsEnabled = obj.optBoolean("analyticsEnabled", current.analyticsEnabled),
            crashReportingEnabled = obj.optBoolean("crashReportingEnabled", current.crashReportingEnabled),
            autoSendCrashReports = obj.optBoolean("autoSendCrashReports", current.autoSendCrashReports),
            backgroundAudioEnabled = obj.optBoolean("backgroundAudioEnabled", current.backgroundAudioEnabled),
            readerFontSizeSp = obj.optInt("readerFontSizeSp", current.readerFontSizeSp).coerceIn(14, 24),
            readerPaperTheme = optEnum("readerPaperTheme", current.readerPaperTheme, ReaderPaperTheme::valueOf),
            readerFontChoice = optEnum("readerFontChoice", current.readerFontChoice, ReaderFontChoice::valueOf),
            readerLineSpacing = optEnum("readerLineSpacing", current.readerLineSpacing, ReaderLineSpacing::valueOf),
            readerBionicReadingEnabled = obj.optBoolean("readerBionicReadingEnabled", current.readerBionicReadingEnabled),
            keepScreenOnInReader = obj.optBoolean("keepScreenOnInReader", current.keepScreenOnInReader),
            quickScrollButtonsEnabled = obj.optBoolean("quickScrollButtonsEnabled", current.quickScrollButtonsEnabled),
            volumeKeyScrollEnabled = obj.optBoolean("volumeKeyScrollEnabled", current.volumeKeyScrollEnabled),
            blockIncognitoScreenshots = obj.optBoolean("blockIncognitoScreenshots", current.blockIncognitoScreenshots)
        )
    }
}
