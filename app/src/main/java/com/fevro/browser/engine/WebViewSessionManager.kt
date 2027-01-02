package com.fevro.browser.engine

import android.annotation.SuppressLint
import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.os.Environment
import android.os.Message
import android.os.SystemClock
import androidx.annotation.RequiresApi
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.ActionMode
import android.view.ContextThemeWrapper
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.HttpAuthHandler
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.SafeBrowsingResponse
import android.webkit.ServiceWorkerController
import android.webkit.SslErrorHandler
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewDatabase
import android.content.ComponentCallbacks2
import android.content.Intent
import android.content.res.Configuration
import android.os.Handler
import android.os.Looper
import java.lang.ref.WeakReference
import androidx.webkit.Profile
import androidx.webkit.ProfileStore
import androidx.webkit.ScriptHandler
import androidx.webkit.UserAgentMetadata
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.fevro.browser.BuildConfig
import com.fevro.browser.R
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.DarkWebpageMode
import com.fevro.browser.data.ImageLoadingPolicy
import com.fevro.browser.data.MixedContentPolicy
import com.fevro.browser.data.SitePermissionEntity
import com.fevro.browser.data.SitePermissionPolicy
import com.fevro.browser.data.ThemeMode
import com.fevro.browser.data.UserAgentProfile
import com.fevro.browser.data.WebCacheMode
import com.fevro.browser.localization.AppLanguage
import com.fevro.browser.viewmodel.ContextMenuPayload
import com.fevro.browser.viewmodel.DevConsoleLevel
import com.fevro.browser.viewmodel.DevPageDiagnostics
import com.fevro.browser.viewmodel.PendingFileChooserRequest
import com.fevro.browser.viewmodel.PendingSitePermissionPrompt
import com.fevro.browser.viewmodel.PendingWebDialog
import com.fevro.browser.viewmodel.SitePermissionKind
import com.fevro.browser.viewmodel.PendingExternalAppPrompt
import com.fevro.browser.viewmodel.TabHistoryEntry
import org.json.JSONObject
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class WebTextSelectionAction {
    SEARCH,
    TRANSLATE,
    SHARE,
    OPEN_IN_NEW_TAB,
    CLIP_TO_NOTES
}

interface WebViewSessionListener {
    fun onPageStarted(tabId: String, url: String)
    fun onPageFinished(tabId: String, url: String, title: String, loadTimeMs: Long?, canGoBack: Boolean, canGoForward: Boolean)
    fun onProgressChanged(tabId: String, progress: Int)
    fun onTitleChanged(tabId: String, title: String)
    fun onTrackerBlocked(tabId: String, url: String)
    fun onTrackerEvent(tabId: String, pageHost: String, requestUrl: String, decision: TrackerBlockDecision) {}
    fun onTrackingParamsStripped(tabId: String, count: Int)
    fun onPopupOrRedirectBlocked(tabId: String, url: String)
    fun onPageError(tabId: String, description: String, errorCode: Int = 0, failingUrl: String = "")
    fun onSslCertificateError(tabId: String, url: String, reason: String)
    fun onSafeBrowsingThreat(tabId: String, threat: SafeBrowsingThreatInfo)
    fun onSitePermissionPromptRequested(prompt: PendingSitePermissionPrompt)
    fun onFindResult(tabId: String, activeMatchOrdinal: Int, numberOfMatches: Int)
    fun onScrollDirectionChanged(scrollingDown: Boolean)
    fun onWebScrollChanged(tabId: String, scrollY: Int) {}
    fun onContextMenuRequested(payload: ContextMenuPayload)
    fun onDownloadRequested(url: String, userAgent: String?, contentDisposition: String?, mimeType: String?)
    fun onFullscreenShow(view: View, callback: WebChromeClient.CustomViewCallback)
    fun onFullscreenHide()
    fun onOpenNewTabUrl(url: String, isIncognito: Boolean)
    fun onExternalAppPromptRequested(prompt: PendingExternalAppPrompt) {}
    fun onExternalAppUnavailable(tabId: String, scheme: String) {}
    fun onLoginFormDetected(tabId: String, pageUrl: String)
    fun onLoginCredentialsCaptured(tabId: String, originUrl: String, username: String, password: String)
    fun onReaderEligibilityDetected(tabId: String, eligible: Boolean)
    fun onFileChooserRequested(request: PendingFileChooserRequest)
    fun onWebDialogRequested(dialog: PendingWebDialog)
    fun onTextSelectionAction(action: WebTextSelectionAction, selectedText: String) {}
    fun onSiteDisplayOverrideApplied(tabId: String, host: String, isDesktopMode: Boolean, textZoomPercent: Int) {}
    fun onConsoleMessageLogged(
        tabId: String,
        level: DevConsoleLevel,
        message: String,
        source: String,
        lineNumber: Int
    ) {}
    fun onWebMediaStateChanged(
        tabId: String,
        isPlaying: Boolean,
        isEnded: Boolean,
        title: String,
        subtitle: String,
        isVideo: Boolean = false,
        videoWidth: Int = 0,
        videoHeight: Int = 0
    )
    fun onElementZapperSelection(
        tabId: String,
        selector: String,
        matchCount: Int,
        hiddenCount: Int
    ) {}
    fun onNetworkRequestLogged(tabId: String, entry: DevNetworkEntry) {}
}

/**
 * Manages a high-speed pool of hardware-accelerated Android WebViews keyed by Tab ID.
 * Includes standby WebView pre-warming, renderer priority tuning, JS/CSS/image optimization,
 * thumbnail snapshotting, Print/PDF export, and Incognito session isolation.
 */
class WebViewSessionManager(
    private val context: Context,
    private val shieldEngine: SwiftShieldEngine,
    private val listener: WebViewSessionListener
) {
    private val pool = ConcurrentHashMap<String, WebView>()
    private val pageStartTimestamps = ConcurrentHashMap<String, Long>()
    private val currentHostByTab = ConcurrentHashMap<String, String>()
    private val currentPageUrlByTab = ConcurrentHashMap<String, String>()
    private val lastPasswordSubmitAtByTab = ConcurrentHashMap<String, Long>()
    private val earlyInjectedUrlByTab = ConcurrentHashMap<String, String>()
    private val incognitoVisitedHosts = ConcurrentHashMap.newKeySet<String>()
    private val sitePermissionsByHost = ConcurrentHashMap<String, SitePermissionEntity>()
    private val hostZoomOverrideTabs = ConcurrentHashMap.newKeySet<String>()
    private val hostDesktopOverrideTabs = ConcurrentHashMap.newKeySet<String>()
    private val pendingSafeBrowsingResponses = ConcurrentHashMap<String, Any>()
    private val bypassedSafeBrowsingUrls = ConcurrentHashMap.newKeySet<String>()
    private val bypassedHttpsUpgradeHosts = ConcurrentHashMap.newKeySet<String>()
    private val httpsUpgradedHostsByTab = ConcurrentHashMap<String, String>()
    private val pendingWebPermissionRequests = ConcurrentHashMap<String, Triple<String, PermissionRequest, Array<String>>>()
    private val pendingGeolocationCallbacks = ConcurrentHashMap<String, Triple<String, String, GeolocationPermissions.Callback>>()
    private val pendingFilePathCallbacks = ConcurrentHashMap<String, Pair<String, ValueCallback<Array<Uri>>>>()
    private val pendingJsResults = ConcurrentHashMap<String, Pair<String, JsResult>>()
    private val pendingJsPromptResults = ConcurrentHashMap<String, Pair<String, JsPromptResult>>()
    private val pendingHttpAuthHandlers = ConcurrentHashMap<String, Pair<String, HttpAuthHandler>>()
    private val mediaActiveTabIds = ConcurrentHashMap.newKeySet<String>()
    private val sandboxedLocalTabIds = ConcurrentHashMap.newKeySet<String>()
    private val bridgeNonceByTab = ConcurrentHashMap<String, String>()
    private val adBlockedCountByTab = ConcurrentHashMap<String, AtomicInteger>()
    private val lastMediaStateAtByTab = ConcurrentHashMap<String, Long>()
    private val documentStartPrivacyHandlers = ConcurrentHashMap<String, ScriptHandler>()
    private val appliedHostPolicyKeyByTab = ConcurrentHashMap<String, String>()
    private val desktopRewriteCountByTab = ConcurrentHashMap<String, Pair<String, Int>>()
    private val pendingReaderChecks = ConcurrentHashMap<String, Runnable>()
    private val tabLastActiveAt = ConcurrentHashMap<String, Long>()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val secureRandom = SecureRandom()
    private var prewarmedWebView: WebView? = null
    private var prewarmScheduled: Boolean = false
    @Volatile
    private var activeTabIdRef: String? = null
    @Volatile
    private var activityContextRef: WeakReference<Activity>? = null
    @Volatile
    private var serviceWorkerConfigured: Boolean = false
    @Volatile
    private var cleanedStaleIncognitoProfile: Boolean = false

    private val defaultSystemUserAgent: String? by lazy {
        runCatching { WebSettings.getDefaultUserAgent(context) }.getOrNull()
    }
    private val chromiumFullVersion: String by lazy {
        BrowserEngineGuards.extractChromiumVersion(defaultSystemUserAgent)
    }
    private val resolvedDesktopUserAgent: String by lazy {
        BrowserEngineGuards.buildDesktopUserAgent(defaultSystemUserAgent)
    }
    private val resolvedMobileUserAgent: String by lazy {
        BrowserEngineGuards.buildMobileUserAgent(defaultSystemUserAgent)
    }

    @Volatile
    private var currentPrefs: BrowserPreferencesState = BrowserPreferencesState()
    @Volatile
    private var prefsRevision: Int = 0
    @Volatile
    private var cachedCosmeticShieldTemplateJs: String = ""
    @Volatile
    private var cachedPerformanceJs: String = ""
    @Volatile
    private var cachedPrivacyHardeningJs: String = ""
    @Volatile
    private var cachedForceDarkJs: String = ""

    init {
        // Build pure-Kotlin scripts eagerly without probing AndroidX WebViewFeature
        // during ViewModel construction (which would synchronously load the WebView APK
        // before MainActivity creates its window).
        rebuildCachedScripts(currentPrefs, includeForceDark = false)
    }

    private fun isWebViewFeatureSupported(feature: String): Boolean {
        return runCatching { WebViewFeature.isFeatureSupported(feature) }.getOrDefault(false)
    }

    private fun generateBridgeNonce(tabId: String): String {
        val bytes = ByteArray(16)
        secureRandom.nextBytes(bytes)
        val hex = buildString(32) {
            for (b in bytes) {
                val v = b.toInt() and 0xFF
                append(HEX_CHARS[v ushr 4])
                append(HEX_CHARS[v and 0x0F])
            }
        }
        bridgeNonceByTab[tabId] = hex
        adBlockedCountByTab[tabId] = AtomicInteger(0)
        return hex
    }

    private fun currentOrNewBridgeNonce(tabId: String): String {
        return bridgeNonceByTab[tabId] ?: generateBridgeNonce(tabId)
    }

    private fun purgeStaleIncognitoProfileIfNeeded() {
        if (cleanedStaleIncognitoProfile) return
        if (pool.values.any { it.tag == INCOGNITO_TAG }) {
            cleanedStaleIncognitoProfile = true
            return
        }
        cleanedStaleIncognitoProfile = true
        if (isMultiProfileIsolationSupported) {
            runCatching {
                val store = ProfileStore.getInstance()
                store.getProfile(INCOGNITO_PROFILE_NAME)?.let { profile ->
                    runCatching {
                        profile.cookieManager.removeAllCookies(null)
                        profile.cookieManager.flush()
                    }
                    runCatching { profile.webStorage.deleteAllData() }
                    runCatching { profile.geolocationPermissions.clearAll() }
                }
                store.deleteProfile(INCOGNITO_PROFILE_NAME)
            }
        }
    }

    private fun isEffectiveDesktopForTab(webView: WebView): Boolean {
        val tabDesktop = (webView.getTag(DESKTOP_TAG_KEY) as? Boolean) ?: false
        val profile = currentPrefs.userAgentProfile
        return tabDesktop ||
            profile == UserAgentProfile.DESKTOP_LINUX ||
            profile == UserAgentProfile.DESKTOP_WINDOWS ||
            profile == UserAgentProfile.DESKTOP_MACOS
    }

    private data class DesktopPlatformSpec(
        val navigatorPlatform: String,
        val uaPlatform: String,
        val architecture: String,
        val bitness: String
    )

    private fun resolveDesktopPlatformSpec(profile: UserAgentProfile = currentPrefs.userAgentProfile): DesktopPlatformSpec {
        return when (profile) {
            UserAgentProfile.DESKTOP_WINDOWS -> DesktopPlatformSpec("Win32", "Windows", "x86", "64")
            UserAgentProfile.DESKTOP_MACOS -> DesktopPlatformSpec("MacIntel", "macOS", "arm", "64")
            else -> DesktopPlatformSpec("Linux x86_64", "Linux", "x86", "64")
        }
    }

    private fun buildDesktopModeJsForCurrentProfile(includeViewportFix: Boolean): String {
        val spec = resolveDesktopPlatformSpec()
        return RenderingOptimizerScripts.buildDesktopModeScript(
            navigatorPlatform = spec.navigatorPlatform,
            uaPlatform = spec.uaPlatform,
            includeViewportFix = includeViewportFix,
            architecture = spec.architecture,
            bitness = spec.bitness
        )
    }

    private fun syncDocumentStartPrivacyScript(tabId: String, webView: WebView) {
        if (!isWebViewFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) return
        documentStartPrivacyHandlers.remove(tabId)?.let { old ->
            runCatching { old.remove() }
        }
        val includeDesktop = isEffectiveDesktopForTab(webView)
        val includeBgAudioShim = currentPrefs.backgroundAudioEnabled
        val combinedScript = buildString {
            if (includeBgAudioShim) {
                append(buildBackgroundAudioVisibilityShim(enabled = true))
                append('\n')
            }
            if (includeDesktop) {
                append(buildDesktopModeJsForCurrentProfile(includeViewportFix = true))
                append('\n')
            }
            if (cachedPrivacyHardeningJs.isNotBlank()) {
                append(cachedPrivacyHardeningJs)
            }
        }
        if (combinedScript.isBlank()) return
        runCatching {
            val handler = WebViewCompat.addDocumentStartJavaScript(webView, combinedScript, setOf("*"))
            documentStartPrivacyHandlers[tabId] = handler
        }
    }

    private fun rebuildCachedScripts(prefs: BrowserPreferencesState, includeForceDark: Boolean = true) {
        cachedCosmeticShieldTemplateJs = if (prefs.cosmeticBlockingEnabled) {
            RenderingOptimizerScripts.buildCosmeticBlockingScript(
                hideAds = prefs.blockAds,
                hideAnnoyances = prefs.blockAnnoyances,
                blockPopups = prefs.blockPopupsAndRedirects,
                bridgeNonce = NONCE_PLACEHOLDER
            )
        } else {
            ""
        }
        val lazyImages = prefs.imageLoadingPolicy == ImageLoadingPolicy.LAZY_OPTIMIZED
        cachedPerformanceJs = if (lazyImages || prefs.cssPerfOptimizationEnabled || prefs.turboModeEnabled) {
            RenderingOptimizerScripts.buildPerformanceScript(
                lazyImages = lazyImages,
                cssPerfOpt = prefs.cssPerfOptimizationEnabled,
                turboMode = prefs.turboModeEnabled
            )
        } else {
            ""
        }
        val jsTrackerGuard = prefs.shieldEnabledGlobally && prefs.blockTrackers
        cachedPrivacyHardeningJs = if (
            prefs.enableWebRtcProtection ||
            prefs.enableAntiFingerprinting ||
            prefs.sendDoNotTrack ||
            prefs.sendGlobalPrivacyControl ||
            jsTrackerGuard
        ) {
            RenderingOptimizerScripts.buildPrivacyHardeningScript(
                blockWebRtcLeak = prefs.enableWebRtcProtection,
                antiFingerprint = prefs.enableAntiFingerprinting,
                sendDoNotTrack = prefs.sendDoNotTrack,
                sendGlobalPrivacyControl = prefs.sendGlobalPrivacyControl,
                blockTrackers = jsTrackerGuard
            )
        } else {
            ""
        }
        cachedForceDarkJs = if (includeForceDark) {
            runCatching { buildForceDarkInjectionScript(prefs) }.getOrDefault("")
        } else {
            ""
        }
    }

    val isMultiProfileIsolationSupported: Boolean
        get() = isWebViewFeatureSupported(WebViewFeature.MULTI_PROFILE)

    private fun getIncognitoProfileOrNull(): Profile? {
        if (!isMultiProfileIsolationSupported) return null
        return runCatching {
            ProfileStore.getInstance().getOrCreateProfile(INCOGNITO_PROFILE_NAME)
        }.getOrNull()
    }

    private fun cookieManagerFor(isIncognito: Boolean): CookieManager {
        if (isIncognito) {
            getIncognitoProfileOrNull()?.let { return it.cookieManager }
        }
        return CookieManager.getInstance()
    }

    fun hasWebView(tabId: String): Boolean = pool.containsKey(tabId)

    fun isTabScrolledToTop(tabId: String): Boolean = (pool[tabId]?.scrollY ?: 0) <= 12

    fun updateSitePermissions(permissions: Map<String, SitePermissionEntity>) {
        sitePermissionsByHost.clear()
        sitePermissionsByHost.putAll(permissions)
        appliedHostPolicyKeyByTab.clear()
        pool.forEach { (tabId, webView) ->
            val host = currentHostByTab[tabId] ?: SwiftShieldEngine.normalizeHost(webView.url.orEmpty())
            applyHostPermissionsToWebView(tabId, webView, host, webView.tag == INCOGNITO_TAG)
        }
    }

    private fun isAppInDarkTheme(prefs: BrowserPreferencesState): Boolean {
        val systemNight = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        return prefs.themeMode == ThemeMode.DARK || prefs.themeMode == ThemeMode.AMOLED ||
            (prefs.themeMode == ThemeMode.SYSTEM && systemNight)
    }

    /**
     * Whether WebViews should advertise dark color scheme (`prefers-color-scheme: dark`,
     * `UI_MODE_NIGHT_YES`, and `android:isLightTheme = false`) so dark-capable sites like
     * Google Search, YouTube, Wikipedia, and GitHub automatically render their native dark theme.
     */
    private fun shouldUseDarkWebContext(prefs: BrowserPreferencesState): Boolean {
        return isAppInDarkTheme(prefs) ||
            prefs.darkWebpageMode == DarkWebpageMode.ALWAYS ||
            prefs.forceDarkWebPages
    }

    private fun isForceDarkOverride(prefs: BrowserPreferencesState): Boolean {
        return prefs.forceDarkWebPages || prefs.darkWebpageMode == DarkWebpageMode.ALWAYS
    }

    /**
     * Whether Chromium should darken websites (either via WebSettingsCompat.setForceDark or
     * WebSettingsCompat.setAlgorithmicDarkeningAllowed).
     */
    private fun isEffectiveDarkWebPage(prefs: BrowserPreferencesState): Boolean {
        return when (prefs.darkWebpageMode) {
            DarkWebpageMode.ALWAYS -> true
            DarkWebpageMode.AUTO -> isAppInDarkTheme(prefs) || prefs.forceDarkWebPages
            DarkWebpageMode.OFF -> prefs.forceDarkWebPages
        }
    }

    private fun hasNativeWebViewDarkening(): Boolean {
        return isWebViewFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING) ||
            isWebViewFeatureSupported(WebViewFeature.FORCE_DARK)
    }

    private fun isEffectiveDarkForHost(prefs: BrowserPreferencesState, host: String): Boolean {
        val perm = if (host.isNotBlank()) sitePermissionsByHost[host] else null
        return when (perm?.darkModePolicy) {
            SitePermissionPolicy.ALLOW -> true
            SitePermissionPolicy.BLOCK -> false
            else -> isEffectiveDarkWebPage(prefs)
        }
    }

    private fun isForceDarkOverrideForHost(prefs: BrowserPreferencesState, host: String): Boolean {
        val perm = if (host.isNotBlank()) sitePermissionsByHost[host] else null
        return when (perm?.darkModePolicy) {
            SitePermissionPolicy.ALLOW -> true
            SitePermissionPolicy.BLOCK -> false
            else -> isForceDarkOverride(prefs)
        }
    }

    private fun applyDarkModeForHost(webView: WebView, host: String, prefs: BrowserPreferencesState) {
        val perm = if (host.isNotBlank()) sitePermissionsByHost[host] else null
        val wantDarkContext = when (perm?.darkModePolicy) {
            SitePermissionPolicy.ALLOW -> true
            SitePermissionPolicy.BLOCK -> false
            else -> shouldUseDarkWebContext(prefs)
        }
        val darkWebEnabled = isEffectiveDarkForHost(prefs, host)
        val forceDarkOverride = isForceDarkOverrideForHost(prefs, host)
        syncWebViewDarkContext(webView, wantDarkContext)
        val s = webView.settings
        if (isWebViewFeatureSupported(WebViewFeature.FORCE_DARK)) {
            runCatching {
                @Suppress("DEPRECATION")
                val mode = if (forceDarkOverride || darkWebEnabled) {
                    WebSettingsCompat.FORCE_DARK_ON
                } else {
                    WebSettingsCompat.FORCE_DARK_OFF
                }
                @Suppress("DEPRECATION")
                WebSettingsCompat.setForceDark(s, mode)
            }
        }
        if (isWebViewFeatureSupported(WebViewFeature.FORCE_DARK_STRATEGY)) {
            runCatching {
                @Suppress("DEPRECATION")
                val strategy = if (forceDarkOverride) {
                    WebSettingsCompat.DARK_STRATEGY_USER_AGENT_DARKENING_ONLY
                } else {
                    WebSettingsCompat.DARK_STRATEGY_PREFER_WEB_THEME_OVER_USER_AGENT_DARKENING
                }
                @Suppress("DEPRECATION")
                WebSettingsCompat.setForceDarkStrategy(s, strategy)
            }
        }
        if (isWebViewFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            runCatching {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, darkWebEnabled)
            }
        }
    }

    private fun buildForceDarkInjectionScript(prefs: BrowserPreferencesState, host: String = ""): String {
        val enabled = isEffectiveDarkForHost(prefs, host)
        val overrideCss = isForceDarkOverrideForHost(prefs, host)
        val nativeActive = hasNativeWebViewDarkening()
        if (!enabled) {
            return RenderingOptimizerScripts.buildForceDarkScript(enabled = false)
        }
        // Always run when Force Dark override is on (to neutralize light-only color-scheme opt-outs)
        // or when the device's WebView lacks native Force Dark / Algorithmic Darkening.
        if (!overrideCss && nativeActive) {
            return RenderingOptimizerScripts.buildForceDarkScript(enabled = false)
        }
        return RenderingOptimizerScripts.buildForceDarkScript(
            enabled = true,
            overrideSiteCss = overrideCss,
            nativeDarkeningActive = nativeActive
        )
    }

    private fun buildNightConfiguration(useDark: Boolean): Configuration {
        return Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (useDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
    }

    fun attachActivity(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val current = activityContextRef?.get()
        if (current === activity) return
        activityContextRef = WeakReference(activity)
        updateAllWebViewContexts()
    }

    fun detachActivity(activity: Activity) {
        val current = activityContextRef?.get()
        if (current != null && current !== activity) return
        activityContextRef = null
        updateAllWebViewContexts()
    }

    private fun updateAllWebViewContexts() {
        val apply: (WebView?) -> Unit = { wv ->
            val audioWebView = wv as? BackgroundAudioWebView
            val wrapper = audioWebView?.context as? MutableContextWrapper
            if (audioWebView != null && wrapper != null) {
                wrapper.baseContext = buildWebViewContext(audioWebView.isDarkThemeContext)
            }
        }
        pool.values.forEach(apply)
        apply(prewarmedWebView)
    }

    private fun buildWebViewContext(useDark: Boolean): Context {
        val themeRes = if (useDark) R.style.Theme_Fevro_WebView_Dark else R.style.Theme_Fevro_WebView_Light
        val liveActivity = activityContextRef?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
        if (liveActivity != null) {
            return ContextThemeWrapper(liveActivity, themeRes).apply {
                applyOverrideConfiguration(buildNightConfiguration(useDark))
            }
        }
        val configContext = context.createConfigurationContext(buildNightConfiguration(useDark))
        return ContextThemeWrapper(configContext, themeRes)
    }

    private fun syncWebViewDarkContext(webView: WebView, wantDark: Boolean): Boolean {
        val bgColor = if (wantDark) 0xFF0B101B.toInt() else 0xFFFFFFFF.toInt()
        webView.setBackgroundColor(bgColor)
        val audioWebView = webView as? BackgroundAudioWebView ?: return false
        if (audioWebView.isDarkThemeContext == wantDark) return false
        audioWebView.isDarkThemeContext = wantDark
        val wrapper = audioWebView.context as? MutableContextWrapper
        if (wrapper != null) {
            wrapper.baseContext = buildWebViewContext(wantDark)
        }
        runCatching {
            audioWebView.dispatchConfigurationChanged(buildNightConfiguration(wantDark))
        }
        return true
    }

    fun refreshThemeForCurrentPreferences() {
        updatePreferences(currentPrefs)
    }

    fun updatePreferences(prefs: BrowserPreferencesState) {
        val prevDebug = currentPrefs.webViewDebuggingEnabled
        val prevDarkWebPage = isEffectiveDarkWebPage(currentPrefs)
        val prevForceDarkOverride = isForceDarkOverride(currentPrefs)
        currentPrefs = prefs
        prefsRevision++
        appliedHostPolicyKeyByTab.clear()
        rebuildCachedScripts(prefs, includeForceDark = pool.isNotEmpty() || prewarmedWebView != null)
        SecureDnsResolver.configure(prefs.secureDnsProvider, prefs.customDnsUrl)
        // Never allow remote WebView DevTools debugging in release builds
        val effectiveDebugging = BuildConfig.DEBUG && prefs.webViewDebuggingEnabled
        if (BuildConfig.DEBUG && (prevDebug != prefs.webViewDebuggingEnabled || effectiveDebugging)) {
            runCatching { WebView.setWebContentsDebuggingEnabled(effectiveDebugging) }
        }
        val wantDarkContext = shouldUseDarkWebContext(prefs)
        val newDarkWebPage = isEffectiveDarkWebPage(prefs)
        val newForceDarkOverride = isForceDarkOverride(prefs)
        val forceDarkJs = if (pool.isNotEmpty()) {
            cachedForceDarkJs.ifEmpty { runCatching { buildForceDarkInjectionScript(prefs) }.getOrDefault("") }
        } else {
            ""
        }

        // Discard standby prewarmed WebView if its theme context no longer matches
        (prewarmedWebView as? BackgroundAudioWebView)?.let { standby ->
            if (standby.isDarkThemeContext != wantDarkContext) {
                runCatching { standby.destroy() }
                prewarmedWebView = null
            }
        }

        pool.forEach { (tabId, webView) ->
            val isIncognito = webView.tag == INCOGNITO_TAG
            val tabDesktopMode = (webView.getTag(DESKTOP_TAG_KEY) as? Boolean) ?: prefs.defaultDesktopMode
            val darkContextFlipped = syncWebViewDarkContext(webView, wantDarkContext)
            applySettingsToWebView(
                webView = webView,
                prefs = prefs,
                isIncognito = isIncognito,
                isDesktopMode = tabDesktopMode,
                textZoomPercent = (webView.getTag(ZOOM_TAG_KEY) as? Int) ?: prefs.defaultTextZoomPercent
            )
            syncDocumentStartPrivacyScript(tabId, webView)
            val host = currentHostByTab[tabId] ?: SwiftShieldEngine.normalizeHost(webView.url.orEmpty())
            applyHostPermissionsToWebView(tabId, webView, host, isIncognito)
            if (tabId in mediaActiveTabIds) {
                val allowBg = prefs.backgroundAudioEnabled
                (webView as? BackgroundAudioWebView)?.keepPlayingInBackground = allowBg
            }
            if (tabId !in sandboxedLocalTabIds) {
                webView.evaluateJavascript("window.__fevroBgAudioAllowed=${prefs.backgroundAudioEnabled};", null)
            }
            val effectiveForceDarkJs = if (host.isNotBlank() && sitePermissionsByHost[host]?.darkModePolicy != null &&
                sitePermissionsByHost[host]?.darkModePolicy != SitePermissionPolicy.DEFAULT
            ) {
                runCatching { buildForceDarkInjectionScript(prefs, host) }.getOrDefault("")
            } else {
                forceDarkJs
            }
            if (tabId !in sandboxedLocalTabIds && effectiveForceDarkJs.isNotEmpty()) {
                webView.evaluateJavascript(effectiveForceDarkJs, null)
            }
            val currentUrl = webView.url.orEmpty()
            if ((darkContextFlipped || prevDarkWebPage != newDarkWebPage || prevForceDarkOverride != newForceDarkOverride) &&
                currentUrl.startsWith("http")
            ) {
                loadUrlWithOptionalHeaders(webView, currentUrl)
            }
        }
    }

    fun resolveSafeBrowsingWarning(tabId: String, proceedAnyway: Boolean, targetUrl: String) {
        val pending = pendingSafeBrowsingResponses.remove(tabId)
        if (proceedAnyway) {
            if (targetUrl.isNotBlank()) {
                bypassedSafeBrowsingUrls.add(targetUrl)
            }
            if (pending != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                runCatching { Api27SafeBrowsingHelper.proceed(pending, true) }
            } else if (targetUrl.isNotBlank()) {
                pool[tabId]?.loadUrl(targetUrl)
            }
        } else {
            if (pending != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                runCatching { Api27SafeBrowsingHelper.backToSafety(pending, true) }
            } else {
                pool[tabId]?.stopLoading()
            }
        }
    }

    fun wasTabHttpsUpgraded(tabId: String, url: String): Boolean {
        val upgradedHost = httpsUpgradedHostsByTab[tabId] ?: return false
        val host = SwiftShieldEngine.normalizeHost(url)
        return host.isNotBlank() && host == upgradedHost && host !in bypassedHttpsUpgradeHosts
    }

    fun loadUrlOverHttpFallback(
        tabId: String,
        url: String,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        textZoomPercent: Int
    ): String? {
        val httpUrl = BrowserEngineGuards.buildHttpFallbackUrl(url) ?: return null
        val host = SwiftShieldEngine.normalizeHost(httpUrl)
        if (host.isNotBlank()) {
            bypassedHttpsUpgradeHosts.add(host)
        }
        httpsUpgradedHostsByTab.remove(tabId)
        loadUrl(
            tabId = tabId,
            url = httpUrl,
            isIncognito = isIncognito,
            isDesktopMode = isDesktopMode,
            textZoomPercent = textZoomPercent
        )
        return httpUrl
    }

    private fun tryAutoHttpFallbackIfUpgraded(
        tabId: String,
        failingUrl: String,
        view: WebView?
    ): Boolean {
        if (!wasTabHttpsUpgraded(tabId, failingUrl)) return false
        val httpUrl = BrowserEngineGuards.buildHttpFallbackUrl(failingUrl) ?: return false
        val host = SwiftShieldEngine.normalizeHost(httpUrl)
        if (host.isBlank() || host in bypassedHttpsUpgradeHosts) return false
        bypassedHttpsUpgradeHosts.add(host)
        httpsUpgradedHostsByTab.remove(tabId)
        currentHostByTab[tabId] = host
        currentPageUrlByTab[tabId] = httpUrl
        val targetView = view ?: pool[tabId] ?: return false
        pageStartTimestamps[tabId] = SystemClock.elapsedRealtime()
        loadUrlWithOptionalHeaders(targetView, httpUrl)
        return true
    }

    private fun maybeUpgradeToHttps(tabId: String?, rawUrl: String): String {
        val host = SwiftShieldEngine.normalizeHost(rawUrl)
        if (host.isNotBlank() && host in bypassedHttpsUpgradeHosts) {
            if (tabId != null) httpsUpgradedHostsByTab.remove(tabId)
            return rawUrl.trim()
        }
        val upgraded = BrowserEngineGuards.upgradeToHttpsIfEligible(rawUrl, currentPrefs.httpsOnlyMode)
        if (tabId != null) {
            if (upgraded != rawUrl.trim() && host.isNotBlank()) {
                httpsUpgradedHostsByTab[tabId] = host
            } else {
                httpsUpgradedHostsByTab.remove(tabId)
            }
        }
        return upgraded
    }

    fun resolvePendingSitePermission(promptId: String, allow: Boolean) {
        val webEntry = pendingWebPermissionRequests.entries.firstOrNull { it.value.first == promptId }
        if (webEntry != null) {
            pendingWebPermissionRequests.remove(webEntry.key, webEntry.value)
            runCatching {
                val approvedResources = webEntry.value.third
                if (allow && approvedResources.isNotEmpty()) {
                    webEntry.value.second.grant(approvedResources)
                } else {
                    webEntry.value.second.deny()
                }
            }
            return
        }
        val geoEntry = pendingGeolocationCallbacks.entries.firstOrNull { it.value.first == promptId }
        if (geoEntry != null) {
            pendingGeolocationCallbacks.remove(geoEntry.key, geoEntry.value)
            runCatching {
                geoEntry.value.third.invoke(geoEntry.value.second, allow, false)
            }
        }
    }

    fun resolveFileChooser(requestId: String, uris: Array<Uri>?) {
        val entry = pendingFilePathCallbacks.entries.firstOrNull { it.value.first == requestId }
        if (entry != null) {
            pendingFilePathCallbacks.remove(entry.key, entry.value)
            runCatching { entry.value.second.onReceiveValue(uris) }
        }
    }

    fun resolveJsAlert(dialogId: String) {
        val entry = pendingJsResults.entries.firstOrNull { it.value.first == dialogId }
        if (entry != null) {
            pendingJsResults.remove(entry.key, entry.value)
            runCatching { entry.value.second.confirm() }
        }
    }

    fun resolveJsConfirm(dialogId: String, confirmed: Boolean) {
        val entry = pendingJsResults.entries.firstOrNull { it.value.first == dialogId }
        if (entry != null) {
            pendingJsResults.remove(entry.key, entry.value)
            runCatching {
                if (confirmed) entry.value.second.confirm() else entry.value.second.cancel()
            }
        }
    }

    fun resolveJsPrompt(dialogId: String, value: String?) {
        val entry = pendingJsPromptResults.entries.firstOrNull { it.value.first == dialogId }
        if (entry != null) {
            pendingJsPromptResults.remove(entry.key, entry.value)
            runCatching {
                if (value != null) entry.value.second.confirm(value) else entry.value.second.cancel()
            }
        }
    }

    fun resolveHttpAuth(dialogId: String, username: String?, password: String?) {
        val entry = pendingHttpAuthHandlers.entries.firstOrNull { it.value.first == dialogId }
        if (entry != null) {
            pendingHttpAuthHandlers.remove(entry.key, entry.value)
            runCatching {
                if (username != null && password != null) {
                    entry.value.second.proceed(username, password)
                } else {
                    entry.value.second.cancel()
                }
            }
        }
    }

    fun loadLocalHtml(tabId: String, isIncognito: Boolean, isDesktopMode: Boolean, textZoomPercent: Int, html: String) {
        val wv = getOrCreateWebView(tabId, isIncognito, isDesktopMode, textZoomPercent)
        // Sandbox untrusted local HTML files: lock down script & storage execution, inject strict CSP, and use an opaque origin
        sandboxedLocalTabIds.add(tabId)
        currentHostByTab.remove(tabId)
        currentPageUrlByTab.remove(tabId)
        bridgeNonceByTab.remove(tabId)
        appliedHostPolicyKeyByTab.remove(tabId)
        wv.settings.javaScriptEnabled = false
        wv.settings.domStorageEnabled = false
        @Suppress("DEPRECATION")
        wv.settings.databaseEnabled = false
        wv.settings.setGeolocationEnabled(false)
        val sandboxedHtml = BrowserEngineGuards.wrapLocalHtmlWithCsp(html)
        wv.loadDataWithBaseURL("about:blank", sandboxedHtml, "text/html", "UTF-8", null)
    }

    private fun cancelPendingCallbacksForTab(tabId: String) {
        pendingFilePathCallbacks.remove(tabId)?.second?.let { runCatching { it.onReceiveValue(null) } }
        pendingJsResults.remove(tabId)?.second?.let { runCatching { it.cancel() } }
        pendingJsPromptResults.remove(tabId)?.second?.let { runCatching { it.cancel() } }
        pendingHttpAuthHandlers.remove(tabId)?.second?.let { runCatching { it.cancel() } }
        pendingWebPermissionRequests.remove(tabId)?.second?.let { runCatching { it.deny() } }
        pendingGeolocationCallbacks.remove(tabId)?.let { (_, origin, cb) ->
            runCatching { cb.invoke(origin, false, false) }
        }
        pendingSafeBrowsingResponses.remove(tabId)?.let { sb ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                runCatching { Api27SafeBrowsingHelper.backToSafety(sb, false) }
            }
        }
    }

    fun controlWebMedia(tabId: String, command: BrowserMediaCommand) {
        val wv = pool[tabId] ?: return
        val pickVideoFn =
            "function pick(){var all=Array.from(document.querySelectorAll('video,audio'));" +
                "return document.querySelector('video[data-fevro-pip=\"1\"]')||" +
                "all.find(function(e){return !e.paused&&!e.ended&&e.readyState>0;})||" +
                "all.find(function(e){return e.tagName==='VIDEO'&&e.readyState>0;})||" +
                "all.find(function(e){return e.readyState>0;})||all[0];}"
        val js = when (command) {
            BrowserMediaCommand.PLAY ->
                "(function(){$pickVideoFn var m=pick();if(m){m.play().catch(function(){});}})();"
            BrowserMediaCommand.PAUSE ->
                "(function(){document.querySelectorAll('video,audio').forEach(function(e){try{e.pause();}catch(_){}});})();"
            BrowserMediaCommand.TOGGLE_PLAY_PAUSE ->
                "(function(){$pickVideoFn var m=pick();if(m){if(m.paused){m.play().catch(function(){});}else{m.pause();}}})();"
            BrowserMediaCommand.NEXT ->
                "(function(){$pickVideoFn var m=pick();if(m){var d=isFinite(m.duration)?m.duration:(m.currentTime+15);m.currentTime=Math.min(d,m.currentTime+15);}})();"
            BrowserMediaCommand.PREVIOUS ->
                "(function(){$pickVideoFn var m=pick();if(m){m.currentTime=Math.max(0,m.currentTime-15);}})();"
            BrowserMediaCommand.SEEK_FORWARD ->
                "(function(){$pickVideoFn var m=pick();if(m){var d=isFinite(m.duration)?m.duration:(m.currentTime+10);m.currentTime=Math.min(d,m.currentTime+10);}})();"
            BrowserMediaCommand.SEEK_BACKWARD ->
                "(function(){$pickVideoFn var m=pick();if(m){m.currentTime=Math.max(0,m.currentTime-10);}})();"
            BrowserMediaCommand.STOP -> {
                mediaActiveTabIds.remove(tabId)
                (wv as? BackgroundAudioWebView)?.keepPlayingInBackground = false
                "(function(){document.querySelectorAll('video,audio').forEach(function(e){try{e.pause();}catch(_){}});})();"
            }
        }
        wv.post { wv.evaluateJavascript(js, null) }
    }

    /**
     * Optimizes an active tab's WebView for Picture-in-Picture mode: keeps rendering timers alive,
     * pins the active HTML5 <video> cleanly into the floating viewport, and resumes playback if the
     * site paused during the window resize transition.
     */
    fun setPipModeForTab(tabId: String, inPip: Boolean, isNativeFullscreen: Boolean = false) {
        val wv = pool[tabId] ?: return
        wv.post {
            if (inPip) {
                (wv as? BackgroundAudioWebView)?.keepPlayingInBackground = true
                wv.onResume()
                wv.resumeTimers()
                if (!isNativeFullscreen) {
                    wv.scrollTo(0, 0)
                    wv.evaluateJavascript(ENTER_PIP_VIDEO_JS, null)
                }
            } else {
                wv.evaluateJavascript(EXIT_PIP_VIDEO_JS, null)
            }
        }
    }

    fun syncBackgroundAudioEnabled(enabled: Boolean) {
        pool.forEach { (tabId, webView) ->
            if (tabId in mediaActiveTabIds) {
                (webView as? BackgroundAudioWebView)?.keepPlayingInBackground = enabled
            }
            if (tabId !in sandboxedLocalTabIds) {
                webView.post {
                    webView.evaluateJavascript("window.__fevroBgAudioAllowed=$enabled;", null)
                }
            }
        }
    }

    fun clearMediaStateForTab(tabId: String) {
        mediaActiveTabIds.remove(tabId)
        (pool[tabId] as? BackgroundAudioWebView)?.keepPlayingInBackground = false
    }

    fun hasActiveMediaForTab(tabId: String): Boolean = tabId in mediaActiveTabIds

    /**
     * Schedules a standby Chromium WebView pre-warm once the main UI thread becomes idle
     * (after the first window surface is attached), avoiding premature offscreen GPU initialization
     * during cold startup while keeping first navigation instantaneous.
     */
    fun prewarm() {
        scheduleStandbyPrewarm()
    }

    private val isEmulatedGpu: Boolean
        get() = GpuEnvironment.isEmulatedGpu

    private fun scheduleStandbyPrewarm() {
        // Skip eager offscreen WebView pre-warming on virtualized/emulated GPUs where
        // initializing Chromium before a tab actually navigates probes missing DRM render nodes
        // ("Failed to open rendernode: No such file or directory") and wastes GPU memory.
        val maxResident = LowRamPolicy.maxResidentWebViews(context)
        if (isEmulatedGpu || LowRamPolicy.isLowRam(context) || prewarmedWebView != null || prewarmScheduled || pool.size >= maxResident) return
        prewarmScheduled = true
        runCatching {
            Looper.getMainLooper().queue.addIdleHandler {
                prewarmScheduled = false
                purgeStaleIncognitoProfileIfNeeded()
                if (prewarmedWebView == null && pool.size < maxResident) {
                    runCatching { prewarmedWebView = createRawWebView() }
                }
                false
            }
        }.onFailure {
            prewarmScheduled = false
        }
    }

    fun getOrCreateWebView(
        tabId: String,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        textZoomPercent: Int
    ): WebView {
        tabLastActiveAt[tabId] = SystemClock.elapsedRealtime()
        pool[tabId]?.let { existing ->
            val currentDesktop = (existing.getTag(DESKTOP_TAG_KEY) as? Boolean) ?: false
            if (currentDesktop != isDesktopMode) {
                existing.setTag(DESKTOP_TAG_KEY, isDesktopMode)
                applyUserAgentAndViewport(existing, isDesktopMode)
                syncDocumentStartPrivacyScript(tabId, existing)
            }
            val currentZoom = (existing.getTag(ZOOM_TAG_KEY) as? Int) ?: 100
            val clampedZoom = textZoomPercent.coerceIn(50, 200)
            if (currentZoom != clampedZoom) {
                existing.setTag(ZOOM_TAG_KEY, clampedZoom)
                existing.settings.textZoom = clampedZoom
            }
            return existing
        }

        val adaptiveMaxResident = LowRamPolicy.maxResidentWebViews(context)
        evictOverflowBackgroundWebViews(protectedTabId = tabId, maxResident = (adaptiveMaxResident - 1).coerceAtLeast(1))
        ensureServiceWorkerConfigured()

        if (isIncognito) {
            purgeStaleIncognitoProfileIfNeeded()
        }
        val useIsolatedProfile = isIncognito && isMultiProfileIsolationSupported
        val webView = if (!useIsolatedProfile && prewarmedWebView != null) {
            prewarmedWebView!!.also {
                prewarmedWebView = null
                scheduleStandbyPrewarm()
            }
        } else {
            createRawWebView()
        }

        if (useIsolatedProfile) {
            // Bind to dedicated Chromium Incognito Profile BEFORE any navigation or storage access
            runCatching {
                WebViewCompat.setProfile(webView, INCOGNITO_PROFILE_NAME)
            }
        }

        webView.tag = if (isIncognito) INCOGNITO_TAG else NORMAL_TAG
        webView.setTag(DESKTOP_TAG_KEY, isDesktopMode)
        webView.setTag(ZOOM_TAG_KEY, textZoomPercent)

        applySettingsToWebView(
            webView = webView,
            prefs = currentPrefs,
            isIncognito = isIncognito,
            isDesktopMode = isDesktopMode,
            textZoomPercent = textZoomPercent
        )

        attachClients(webView, tabId, isIncognito)
        pool[tabId] = webView
        return webView
    }

    private fun ensureServiceWorkerConfigured() {
        if (serviceWorkerConfigured || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        serviceWorkerConfigured = true
        runCatching {
            val swSettings = ServiceWorkerController.getInstance().serviceWorkerWebSettings
            swSettings.allowFileAccess = false
            swSettings.allowContentAccess = false
            swSettings.blockNetworkLoads = false
            swSettings.cacheMode = WebSettings.LOAD_DEFAULT
        }
    }

    private fun evictOverflowBackgroundWebViews(protectedTabId: String?, maxResident: Int) {
        if (pool.size <= maxResident) return
        val candidates = pool.keys
            .filter { id ->
                id != protectedTabId &&
                    id != activeTabIdRef &&
                    id !in mediaActiveTabIds
            }
            .sortedBy { tabLastActiveAt[it] ?: 0L }
        var excess = pool.size - maxResident
        for (evictId in candidates) {
            if (excess <= 0) break
            destroyTab(evictId)
            excess--
        }
    }

    /**
     * Responds to Android system memory pressure so foreground heavy web apps
     * (Polymarket, Perp DEXs, GitHub Codespaces) retain enough renderer RAM instead of OOMing.
     */
    @Suppress("DEPRECATION")
    fun trimInactiveWebViews(level: Int) {
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            prewarmedWebView?.let { standby ->
                runCatching { standby.destroy() }
                prewarmedWebView = null
            }
        }
        val baseMax = LowRamPolicy.maxResidentWebViews(context)
        val targetMaxResident = LowRamPolicy.maxResidentOnTrim(level, baseMax)
        if (targetMaxResident < pool.size) {
            evictOverflowBackgroundWebViews(protectedTabId = activeTabIdRef, maxResident = targetMaxResident)
        }
    }

    fun getWebView(tabId: String): WebView? = pool[tabId]

    fun loadUrl(tabId: String, url: String, isIncognito: Boolean, isDesktopMode: Boolean, textZoomPercent: Int) {
        val trimmed = url.trim()
        if (!trimmed.startsWith("http://", ignoreCase = true) && !trimmed.startsWith("https://", ignoreCase = true)) {
            return
        }
        val webView = getOrCreateWebView(tabId, isIncognito, isDesktopMode, textZoomPercent)

        // Apply HTTPS-First upgrade, Desktop subdomain rewrite, and tracking-parameter cleanup consistently on direct loads
        var targetUrl = maybeUpgradeToHttps(tabId, trimmed)
        if (isDesktopMode) {
            targetUrl = BrowserEngineGuards.rewriteUrlForDesktopMode(targetUrl, desktopEnabled = true)
        }
        val sanitized = shieldEngine.sanitizeTrackingParameters(targetUrl)
        if (sanitized.strippedCount > 0) {
            targetUrl = sanitized.cleanUrl
            listener.onTrackingParamsStripped(tabId, sanitized.strippedCount)
        }

        if (currentPrefs.safeBrowsingWarningsEnabled && targetUrl !in bypassedSafeBrowsingUrls && trimmed !in bypassedSafeBrowsingUrls) {
            val localThreat = SafeBrowsingGuard.evaluateUrl(targetUrl)
            if (localThreat != null) {
                webView.stopLoading()
                listener.onSafeBrowsingThreat(tabId, localThreat)
                return
            }
        }
        val normalizedHost = SwiftShieldEngine.normalizeHost(targetUrl)
        if (sandboxedLocalTabIds.remove(tabId)) {
            appliedHostPolicyKeyByTab.remove(tabId)
            webView.settings.allowFileAccess = false
        }
        currentHostByTab[tabId] = normalizedHost
        currentPageUrlByTab[tabId] = targetUrl
        desktopRewriteCountByTab.remove(tabId)
        // Let applyHostPermissionsToWebView exclusively enforce global + per-site JS/storage policy
        applyHostPermissionsToWebView(tabId, webView, normalizedHost, isIncognito)
        if (isIncognito && normalizedHost.isNotBlank()) {
            incognitoVisitedHosts.add(normalizedHost)
        }
        pageStartTimestamps[tabId] = SystemClock.elapsedRealtime()
        loadUrlWithOptionalHeaders(webView, targetUrl)
    }

    private fun loadUrlWithOptionalHeaders(
        webView: WebView,
        url: String,
        bypassCache: Boolean = false
    ) {
        val headers = buildPrivacyRequestHeaders(bypassCache = bypassCache)
        if (headers.isEmpty()) {
            webView.loadUrl(url)
        } else {
            webView.loadUrl(url, headers)
        }
    }

    private fun buildPrivacyRequestHeaders(
        bypassCache: Boolean = false
    ): Map<String, String> {
        val prefs = currentPrefs
        val selectedLang = AppLanguage.fromTag(prefs.appLanguageTag)
        // Do NOT manually inject Sec-CH-* headers via WebView.loadUrl(url, extraHeaders):
        // Chromium sends native Client Hints via UserAgentMetadata, and extra Sec-CH-* headers
        // break strict servers, CDNs, WAFs, and OAuth/login flows with 400/403 rejections.
        return buildMap {
            if (bypassCache) {
                put("Cache-Control", "no-cache")
            }
            if (prefs.sendDoNotTrack) put("DNT", "1")
            if (prefs.sendGlobalPrivacyControl) put("Sec-GPC", "1")
            if (selectedLang != AppLanguage.SYSTEM) {
                put("Accept-Language", AppLanguage.acceptLanguageHeader(selectedLang))
            }
        }
    }

    fun syncCookiePolicyForActiveTab(isIncognito: Boolean, host: String? = null) {
        if (pool.isEmpty()) return
        runCatching {
            val cookieOverride = host?.let { sitePermissionsByHost[it]?.cookiesPolicy }
            val isolated = isIncognito && isMultiProfileIsolationSupported
            val cm = cookieManagerFor(isIncognito)
            val accept = when {
                isIncognito && !isolated -> false
                cookieOverride == SitePermissionPolicy.BLOCK -> false
                cookieOverride == SitePermissionPolicy.ALLOW -> true
                else -> true
            }
            cm.setAcceptCookie(accept)
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applyHostPermissionsToWebView(tabId: String, webView: WebView, host: String, isIncognito: Boolean) {
        if (tabId in sandboxedLocalTabIds) {
            appliedHostPolicyKeyByTab[tabId] = "SANDBOXED"
            val s = webView.settings
            s.javaScriptEnabled = false
            s.domStorageEnabled = false
            @Suppress("DEPRECATION")
            s.databaseEnabled = false
            s.setGeolocationEnabled(false)
            return
        }

        val policyKey = "$prefsRevision|$isIncognito|$host"
        if (appliedHostPolicyKeyByTab[tabId] == policyKey) return
        appliedHostPolicyKeyByTab[tabId] = policyKey

        val perm = if (host.isNotBlank()) sitePermissionsByHost[host] else null
        val pageUrl = currentPageUrlByTab[tabId].orEmpty()
        val isHeavyApp = HeavyWebAppEngine.isHeavyWebApp(host, pageUrl)
        val needsCrossOriginAuth = HeavyWebAppEngine.needsCrossOriginAuthCookies(host, pageUrl)
        val s = webView.settings
        s.javaScriptEnabled = when (perm?.javascriptPolicy) {
            SitePermissionPolicy.ALLOW -> true
            SitePermissionPolicy.BLOCK -> false
            else -> currentPrefs.javaScriptEnabled
        }
        val isolated = isIncognito && isMultiProfileIsolationSupported
        val allowStorage = (!isIncognito || isolated) && (currentPrefs.domStorageEnabled || isHeavyApp)
        s.domStorageEnabled = allowStorage
        @Suppress("DEPRECATION")
        s.databaseEnabled = allowStorage
        if (isHeavyApp && !isIncognito && currentPrefs.webCacheMode != WebCacheMode.NO_CACHE) {
            s.cacheMode = WebSettings.LOAD_DEFAULT
        }
        s.mediaPlaybackRequiresUserGesture = when (perm?.autoplayPolicy) {
            SitePermissionPolicy.ALLOW -> false
            SitePermissionPolicy.BLOCK -> true
            else -> currentPrefs.requireUserGestureForMedia
        }
        val geoEnabled = currentPrefs.allowGeolocationGlobally && perm?.locationPolicy != SitePermissionPolicy.BLOCK
        s.setGeolocationEnabled(geoEnabled)
        syncCookiePolicyForActiveTab(isIncognito, host)
        val allowThirdParty = when {
            isIncognito && !isolated -> false
            perm?.cookiesPolicy == SitePermissionPolicy.BLOCK -> false
            perm?.cookiesPolicy == SitePermissionPolicy.ALLOW -> true
            needsCrossOriginAuth -> true
            else -> !currentPrefs.blockThirdPartyCookies
        }
        runCatching {
            cookieManagerFor(isIncognito).setAcceptThirdPartyCookies(webView, allowThirdParty)
        }

        // Per-site Display & Reading overrides (Zoom, Desktop Mode, Dark Mode)
        var displayChanged = false
        val currentDesktop = (webView.getTag(DESKTOP_TAG_KEY) as? Boolean) ?: currentPrefs.defaultDesktopMode
        var effectiveDesktop = currentDesktop
        when (perm?.desktopModePolicy) {
            SitePermissionPolicy.ALLOW -> {
                hostDesktopOverrideTabs.add(tabId)
                if (!currentDesktop) {
                    effectiveDesktop = true
                    webView.setTag(DESKTOP_TAG_KEY, true)
                    applyUserAgentAndViewport(webView, true)
                    syncDocumentStartPrivacyScript(tabId, webView)
                    displayChanged = true
                }
            }
            SitePermissionPolicy.BLOCK -> {
                hostDesktopOverrideTabs.add(tabId)
                if (currentDesktop) {
                    effectiveDesktop = false
                    webView.setTag(DESKTOP_TAG_KEY, false)
                    applyUserAgentAndViewport(webView, false)
                    syncDocumentStartPrivacyScript(tabId, webView)
                    displayChanged = true
                }
            }
            else -> {
                if (hostDesktopOverrideTabs.remove(tabId) && currentDesktop != currentPrefs.defaultDesktopMode) {
                    effectiveDesktop = currentPrefs.defaultDesktopMode
                    webView.setTag(DESKTOP_TAG_KEY, effectiveDesktop)
                    applyUserAgentAndViewport(webView, effectiveDesktop)
                    syncDocumentStartPrivacyScript(tabId, webView)
                    displayChanged = true
                }
            }
        }

        val currentZoom = (webView.getTag(ZOOM_TAG_KEY) as? Int) ?: currentPrefs.defaultTextZoomPercent
        var effectiveZoom = currentZoom
        val siteZoom = perm?.textZoomPercent ?: 0
        if (siteZoom in 50..200) {
            hostZoomOverrideTabs.add(tabId)
            if (currentZoom != siteZoom) {
                effectiveZoom = siteZoom
                webView.setTag(ZOOM_TAG_KEY, siteZoom)
                s.textZoom = siteZoom
                displayChanged = true
            }
        } else if (hostZoomOverrideTabs.remove(tabId)) {
            val defaultZoom = currentPrefs.defaultTextZoomPercent.coerceIn(50, 200)
            if (currentZoom != defaultZoom) {
                effectiveZoom = defaultZoom
                webView.setTag(ZOOM_TAG_KEY, defaultZoom)
                s.textZoom = defaultZoom
                displayChanged = true
            }
        }

        applyDarkModeForHost(webView, host, currentPrefs)
        if (perm != null && perm.darkModePolicy != SitePermissionPolicy.DEFAULT && tabId !in sandboxedLocalTabIds) {
            val siteDarkJs = runCatching { buildForceDarkInjectionScript(currentPrefs, host) }.getOrDefault("")
            if (siteDarkJs.isNotEmpty()) {
                webView.evaluateJavascript(siteDarkJs, null)
            }
        }

        if (displayChanged && host.isNotBlank()) {
            listener.onSiteDisplayOverrideApplied(tabId, host, effectiveDesktop, effectiveZoom)
        }
    }

    fun reload(tabId: String) {
        pool[tabId]?.let {
            pageStartTimestamps[tabId] = SystemClock.elapsedRealtime()
            it.reload()
        }
    }

    fun stopLoading(tabId: String) {
        pool[tabId]?.stopLoading()
    }

    fun goBack(tabId: String): Boolean {
        val wv = pool[tabId] ?: return false
        return if (wv.canGoBack()) {
            wv.goBack()
            true
        } else {
            false
        }
    }

    fun goForward(tabId: String): Boolean {
        val wv = pool[tabId] ?: return false
        return if (wv.canGoForward()) {
            wv.goForward()
            true
        } else {
            false
        }
    }

    fun goToHistoryIndex(tabId: String, targetIndex: Int) {
        val wv = pool[tabId] ?: return
        val list = wv.copyBackForwardList()
        val steps = targetIndex - list.currentIndex
        if (steps != 0 && wv.canGoBackOrForward(steps)) {
            wv.goBackOrForward(steps)
        }
    }

    fun getTabHistory(tabId: String): List<TabHistoryEntry> {
        val wv = pool[tabId] ?: return emptyList()
        val list = wv.copyBackForwardList()
        val items = mutableListOf<TabHistoryEntry>()
        for (i in 0 until list.size) {
            val item = list.getItemAtIndex(i)
            items.add(
                TabHistoryEntry(
                    index = i,
                    title = item.title?.takeIf { it.isNotBlank() } ?: item.url.orEmpty(),
                    url = item.url.orEmpty(),
                    isCurrent = i == list.currentIndex
                )
            )
        }
        return items.reversed()
    }

    /**
     * Switches a tab between Desktop Site and Mobile Site, updating UA, Client Hints metadata,
     * viewport configuration, and rewriting mobile subdomains (e.g. m.youtube.com -> www.youtube.com)
     * before forcing a fresh load so the desktop layout takes effect immediately.
     */
    fun setDesktopMode(tabId: String, enabled: Boolean): String? {
        val wv = pool[tabId] ?: return null
        wv.setTag(DESKTOP_TAG_KEY, enabled)
        applyUserAgentAndViewport(wv, enabled)
        syncDocumentStartPrivacyScript(tabId, wv)
        if (!enabled) {
            runCatching { wv.setInitialScale(0) }
        }
        desktopRewriteCountByTab.remove(tabId)
        val currentUrl = wv.url?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?: currentPageUrlByTab[tabId]?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
            ?: return null
        val targetUrl = BrowserEngineGuards.rewriteUrlForDesktopMode(currentUrl, desktopEnabled = enabled)
        pageStartTimestamps[tabId] = SystemClock.elapsedRealtime()
        earlyInjectedUrlByTab.remove(tabId)
        wv.stopLoading()
        if (!enabled) {
            runCatching { wv.setInitialScale(0) }
        }
        loadUrlWithOptionalHeaders(wv, targetUrl, bypassCache = true)
        return targetUrl
    }

    fun setTextZoom(tabId: String, zoomPercent: Int) {
        val wv = pool[tabId] ?: return
        val clamped = zoomPercent.coerceIn(50, 200)
        wv.setTag(ZOOM_TAG_KEY, clamped)
        wv.settings.textZoom = clamped
    }

    fun findInPage(tabId: String, query: String) {
        val wv = pool[tabId] ?: return
        if (query.isBlank()) {
            wv.clearMatches()
            listener.onFindResult(tabId, 0, 0)
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(tabId: String, forward: Boolean) {
        pool[tabId]?.findNext(forward)
    }

    fun clearFindMatches(tabId: String) {
        pool[tabId]?.clearMatches()
    }

    fun autofillCredentials(
        tabId: String,
        expectedOriginUrl: String,
        username: String,
        password: String,
        onDone: (Boolean) -> Unit = {}
    ) {
        val wv = pool[tabId]
        if (wv == null) {
            onDone(false)
            return
        }
        val expectedCanonical = canonicalHttpsOrigin(runCatching { Uri.parse(expectedOriginUrl) }.getOrNull())
        if (expectedCanonical == null) {
            onDone(false)
            return
        }
        // Re-verify live WebView URL on the UI thread AND inside JS (window.location.origin) to prevent TOCTOU cross-origin autofill
        wv.post {
            val liveUri = runCatching { Uri.parse(wv.url.orEmpty()) }.getOrNull()
            val liveCanonical = canonicalHttpsOrigin(liveUri)
            val jsExpectedOrigin = jsHttpsOrigin(liveUri)
            if (liveCanonical == null || liveCanonical != expectedCanonical || jsExpectedOrigin.isNullOrBlank()) {
                onDone(false)
                return@post
            }
            wv.evaluateJavascript(
                RenderingOptimizerScripts.buildPasswordAutofillScript(username, password, jsExpectedOrigin)
            ) { raw ->
                onDone(raw == "true")
            }
        }
    }

    fun extractReaderArticle(tabId: String, onResult: (String?) -> Unit) {
        val wv = pool[tabId]
        if (wv == null) {
            onResult(null)
            return
        }
        wv.evaluateJavascript(RenderingOptimizerScripts.READER_EXTRACTOR_JS) { raw ->
            val unescaped = unquoteJsJson(raw)
            onResult(unescaped)
        }
    }

    fun extractPageSource(tabId: String, onResult: (String) -> Unit) {
        val wv = pool[tabId]
        if (wv == null) {
            onResult("")
            return
        }
        wv.evaluateJavascript("document.documentElement ? document.documentElement.outerHTML : ''") { raw ->
            val decoded = unquoteJsJson(raw).orEmpty()
            onResult(decoded)
        }
    }

    fun evaluateDevToolsJs(tabId: String, code: String, onResult: (String) -> Unit) {
        val wv = pool[tabId]
        if (wv == null) {
            onResult("No active WebView for this tab.")
            return
        }
        val wrapped = """
            (function(){
              try {
                var r = (0, eval)(${JSONObject.quote(code)});
                if (r === undefined) return 'undefined';
                if (r === null) return 'null';
                if (typeof r === 'object') {
                  try { return JSON.stringify(r, null, 2); } catch(e) { return String(r); }
                }
                return String(r);
              } catch(err) {
                return 'Error: ' + (err && err.message ? err.message : String(err));
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(wrapped) { raw ->
            val decoded = unquoteJsJson(raw) ?: raw ?: "undefined"
            onResult(decoded.take(8_000))
        }
    }

    @Volatile
    private var userScriptRules: List<com.fevro.browser.data.UserScriptRule> = emptyList()
    private val mutedTabIds = java.util.Collections.synchronizedSet(HashSet<String>())

    fun updateUserScriptRules(rules: List<com.fevro.browser.data.UserScriptRule>) {
        userScriptRules = rules
    }

    fun setTabMuted(tabId: String, muted: Boolean) {
        if (muted) mutedTabIds.add(tabId) else mutedTabIds.remove(tabId)
        val wv = pool[tabId] ?: return
        wv.evaluateJavascript(buildTabMuteScript(muted), null)
    }

    fun isTabMuted(tabId: String): Boolean = tabId in mutedTabIds

    private fun buildTabMuteScript(muted: Boolean): String = """
        (function(){
          try {
            window.__fevroTabMuted = $muted;
            var applyMute = function(root){
              if (!root || !root.querySelectorAll) return;
              root.querySelectorAll('audio,video').forEach(function(el){
                try {
                  el.muted = $muted;
                  if ($muted) el.volume = 0;
                  else if (el.volume === 0) el.volume = 1;
                } catch(e){}
              });
            };
            applyMute(document);
            if ($muted && !window.__fevroMuteObs) {
              window.__fevroMuteObs = new MutationObserver(function(){
                if (window.__fevroTabMuted) applyMute(document);
              });
              if (document.documentElement) {
                window.__fevroMuteObs.observe(document.documentElement, { childList: true, subtree: true });
              }
            } else if (!$muted && window.__fevroMuteObs) {
              window.__fevroMuteObs.disconnect();
              window.__fevroMuteObs = null;
            }
          } catch(e) {}
        })();
    """.trimIndent()

    fun scrollWebViewToEdge(tabId: String, toBottom: Boolean) {
        val wv = pool[tabId] ?: return
        val script = if (toBottom) {
            "window.scrollTo({top: Math.max(document.body.scrollHeight, document.documentElement.scrollHeight), behavior: 'smooth'});"
        } else {
            "window.scrollTo({top: 0, behavior: 'smooth'});"
        }
        wv.evaluateJavascript(script, null)
    }

    fun scrollWebViewByPage(tabId: String, scrollDown: Boolean) {
        val wv = pool[tabId] ?: return
        val delta = if (scrollDown) "Math.round(window.innerHeight * 0.82)" else "-Math.round(window.innerHeight * 0.82)"
        wv.evaluateJavascript("window.scrollBy({top: $delta, behavior: 'smooth'});", null)
    }

    fun captureTabSnapshot(tabId: String): Bitmap? {
        val wv = pool[tabId] ?: return null
        val w = wv.width
        val h = wv.height
        if (w <= 0 || h <= 0) return null
        return runCatching {
            val maxDim = 1600
            val scale = minOf(1f, maxDim.toFloat() / maxOf(w, h).toFloat())
            val outW = (w * scale).toInt().coerceAtLeast(1)
            val outH = (h * scale).toInt().coerceAtLeast(1)
            val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            if (scale < 1f) canvas.scale(scale, scale)
            canvas.translate(-wv.scrollX.toFloat(), -wv.scrollY.toFloat())
            wv.draw(canvas)
            bmp
        }.getOrNull()
    }

    fun setElementZapperEnabled(tabId: String, enabled: Boolean) {
        val wv = pool[tabId] ?: return
        if (tabId in sandboxedLocalTabIds) return
        if (enabled) {
            val nonce = currentOrNewBridgeNonce(tabId)
            wv.evaluateJavascript(ElementZapperScripts.buildEnableZapperJs(nonce), null)
        } else {
            wv.evaluateJavascript(ElementZapperScripts.DISABLE_ZAPPER_JS, null)
        }
    }

    fun zapperSelectParent(tabId: String) {
        val wv = pool[tabId] ?: return
        wv.evaluateJavascript(ElementZapperScripts.ZAPPER_SELECT_PARENT_JS, null)
    }

    fun zapperHideSelected(tabId: String) {
        val wv = pool[tabId] ?: return
        wv.evaluateJavascript(ElementZapperScripts.ZAPPER_HIDE_SELECTED_JS, null)
    }

    fun zapperUndoHide(tabId: String) {
        val wv = pool[tabId] ?: return
        wv.evaluateJavascript(ElementZapperScripts.ZAPPER_UNDO_HIDE_JS, null)
    }

    fun setMediaPlaybackRate(tabId: String, rate: Float) {
        val wv = pool[tabId] ?: return
        if (tabId in sandboxedLocalTabIds) return
        wv.evaluateJavascript(ElementZapperScripts.buildPlaybackRateJs(rate), null)
    }

    fun seekWebMedia(tabId: String, deltaSeconds: Int) {
        val wv = pool[tabId] ?: return
        if (tabId in sandboxedLocalTabIds) return
        wv.evaluateJavascript(ElementZapperScripts.buildSeekDeltaJs(deltaSeconds), null)
    }

    fun extractPageMedia(tabId: String, onResult: (List<ExtractedPageMedia>) -> Unit) {
        val wv = pool[tabId]
        if (wv == null || tabId in sandboxedLocalTabIds) {
            onResult(emptyList())
            return
        }
        wv.evaluateJavascript(ElementZapperScripts.EXTRACT_PAGE_MEDIA_JS) { raw ->
            onResult(ElementZapperScripts.parseExtractedMediaJson(raw))
        }
    }

    fun saveWebArchive(tabId: String, targetFile: java.io.File, onResult: (java.io.File?) -> Unit) {
        val wv = pool[tabId]
        if (wv == null || tabId in sandboxedLocalTabIds) {
            onResult(null)
            return
        }
        runCatching {
            targetFile.parentFile?.mkdirs()
            wv.saveWebArchive(targetFile.absolutePath, false) { savedPath ->
                val saved = savedPath?.let { java.io.File(it) }?.takeIf { it.exists() && it.length() > 0L }
                onResult(saved)
            }
        }.onFailure {
            onResult(null)
        }
    }

    fun loadWebArchiveFile(
        tabId: String,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        textZoomPercent: Int,
        archiveFile: java.io.File
    ) {
        val wv = getOrCreateWebView(tabId, isIncognito, isDesktopMode, textZoomPercent)
        // Sandbox offline .mht archive: disable JS & storage, enable file access strictly for this archived tab
        sandboxedLocalTabIds.add(tabId)
        currentHostByTab.remove(tabId)
        currentPageUrlByTab.remove(tabId)
        bridgeNonceByTab.remove(tabId)
        appliedHostPolicyKeyByTab.remove(tabId)
        wv.settings.javaScriptEnabled = false
        wv.settings.domStorageEnabled = false
        @Suppress("DEPRECATION")
        wv.settings.databaseEnabled = false
        wv.settings.setGeolocationEnabled(false)
        wv.settings.allowFileAccess = true
        wv.loadUrl(Uri.fromFile(archiveFile).toString())
    }

    fun extractDevPageDiagnostics(tabId: String, onResult: (DevPageDiagnostics?) -> Unit) {
        val wv = pool[tabId]
        if (wv == null) {
            onResult(null)
            return
        }
        val script = """
            (function(){
              try {
                var nav = (performance && performance.getEntriesByType) ? performance.getEntriesByType('navigation')[0] : null;
                var dnsMs = nav ? Math.max(0, Math.round(nav.domainLookupEnd - nav.domainLookupStart)) : 0;
                var tcpMs = nav ? Math.max(0, Math.round(nav.connectEnd - nav.connectStart)) : 0;
                var ttfbMs = nav ? Math.max(0, Math.round(nav.responseStart - nav.requestStart)) : 0;
                var domIntMs = nav ? Math.max(0, Math.round(nav.domInteractive)) : 0;
                var loadMs = nav ? Math.max(0, Math.round(nav.loadEventEnd || nav.duration || 0)) : 0;
                function readStorage(st) {
                  var out = [];
                  try {
                    var n = Math.min(st.length, 40);
                    for (var i = 0; i < n; i++) {
                      var k = st.key(i);
                      if (k !== null) out.push([String(k).slice(0, 120), String(st.getItem(k) || '').slice(0, 400)]);
                    }
                  } catch(e) {}
                  return out;
                }
                var cookies = [];
                try {
                  if (document.cookie) {
                    var parts = document.cookie.split(';');
                    for (var i = 0; i < Math.min(parts.length, 40); i++) {
                      var p = parts[i].trim();
                      if (!p) continue;
                      var eq = p.indexOf('=');
                      if (eq > 0) cookies.push([p.slice(0, eq).trim(), p.slice(eq + 1).trim().slice(0, 300)]);
                      else cookies.push([p, '']);
                    }
                  }
                } catch(e) {}
                return JSON.stringify({
                  url: String(location.href || ''),
                  title: String(document.title || ''),
                  readyState: String(document.readyState || ''),
                  charset: String(document.characterSet || ''),
                  viewportWidth: window.innerWidth || 0,
                  viewportHeight: window.innerHeight || 0,
                  devicePixelRatio: window.devicePixelRatio || 1,
                  userAgent: String(navigator.userAgent || ''),
                  domNodeCount: document.getElementsByTagName('*').length,
                  scriptCount: document.scripts ? document.scripts.length : 0,
                  stylesheetCount: document.styleSheets ? document.styleSheets.length : 0,
                  imageCount: document.images ? document.images.length : 0,
                  linkCount: document.links ? document.links.length : 0,
                  iframeCount: document.getElementsByTagName('iframe').length,
                  dnsMs: dnsMs,
                  tcpMs: tcpMs,
                  ttfbMs: ttfbMs,
                  domInteractiveMs: domIntMs,
                  loadCompleteMs: loadMs,
                  localStorage: readStorage(window.localStorage),
                  sessionStorage: readStorage(window.sessionStorage),
                  cookies: cookies
                });
              } catch(e) {
                return '';
              }
            })();
        """.trimIndent()
        wv.evaluateJavascript(script) { raw ->
            val decoded = unquoteJsJson(raw)
            if (decoded.isNullOrBlank()) {
                onResult(null)
                return@evaluateJavascript
            }
            val parsed = runCatching {
                val j = JSONObject(decoded)
                fun parsePairs(key: String): List<Pair<String, String>> {
                    val arr = j.optJSONArray(key) ?: return emptyList()
                    val list = ArrayList<Pair<String, String>>(arr.length())
                    for (i in 0 until arr.length()) {
                        val pair = arr.optJSONArray(i) ?: continue
                        if (pair.length() >= 2) {
                            list.add(pair.optString(0) to pair.optString(1))
                        }
                    }
                    return list
                }
                DevPageDiagnostics(
                    url = j.optString("url"),
                    title = j.optString("title"),
                    readyState = j.optString("readyState"),
                    charset = j.optString("charset"),
                    viewportWidth = j.optInt("viewportWidth"),
                    viewportHeight = j.optInt("viewportHeight"),
                    devicePixelRatio = j.optDouble("devicePixelRatio", 1.0).toFloat(),
                    userAgent = j.optString("userAgent"),
                    domNodeCount = j.optInt("domNodeCount"),
                    scriptCount = j.optInt("scriptCount"),
                    stylesheetCount = j.optInt("stylesheetCount"),
                    imageCount = j.optInt("imageCount"),
                    linkCount = j.optInt("linkCount"),
                    iframeCount = j.optInt("iframeCount"),
                    dnsMs = j.optLong("dnsMs"),
                    tcpMs = j.optLong("tcpMs"),
                    ttfbMs = j.optLong("ttfbMs"),
                    domInteractiveMs = j.optLong("domInteractiveMs"),
                    loadCompleteMs = j.optLong("loadCompleteMs"),
                    localStorageEntries = parsePairs("localStorage"),
                    sessionStorageEntries = parsePairs("sessionStorage"),
                    cookies = parsePairs("cookies")
                )
            }.getOrNull()
            onResult(parsed)
        }
    }

    fun printCurrentPage(activityContext: Context, tabId: String, jobTitle: String) {
        val wv = pool[tabId] ?: return
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val adapter = wv.createPrintDocumentAdapter(jobTitle.ifBlank { "Web Page" })
        printManager.print(
            "Browser - ${jobTitle.take(32)}",
            adapter,
            PrintAttributes.Builder().build()
        )
    }

    fun captureThumbnail(tabId: String): Bitmap? {
        val wv = pool[tabId] ?: return null
        if (wv.width <= 0 || wv.height <= 0) return null
        return runCatching {
            val targetWidth = 320
            val scale = targetWidth.toFloat() / wv.width.toFloat()
            val targetHeight = (wv.height * scale).toInt().coerceIn(240, 520)
            val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            canvas.translate(-wv.scrollX.toFloat(), -wv.scrollY.toFloat())
            wv.draw(canvas)
            bitmap
        }.getOrNull()
    }

    fun pauseInactiveTabs(activeTabId: String, additionalVisibleTabIds: Set<String> = emptySet()) {
        activeTabIdRef = activeTabId
        tabLastActiveAt[activeTabId] = SystemClock.elapsedRealtime()
        additionalVisibleTabIds.forEach { tabLastActiveAt[it] = SystemClock.elapsedRealtime() }
        pool.forEach { (id, wv) ->
            if (id == activeTabId || id in additionalVisibleTabIds || id in mediaActiveTabIds) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val waiveWhenHidden = if (id in mediaActiveTabIds && currentPrefs.backgroundAudioEnabled) false else isEmulatedGpu
                    runCatching { wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, waiveWhenHidden) }
                }
                wv.onResume()
                wv.resumeTimers()
            } else {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    runCatching { wv.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_BOUND, true) }
                }
                wv.onPause()
            }
        }
    }

    fun destroyTab(tabId: String) {
        cancelPendingCallbacksForTab(tabId)
        tabLastActiveAt.remove(tabId)
        currentHostByTab.remove(tabId)
        currentPageUrlByTab.remove(tabId)
        sandboxedLocalTabIds.remove(tabId)
        bridgeNonceByTab.remove(tabId)
        adBlockedCountByTab.remove(tabId)
        lastMediaStateAtByTab.remove(tabId)
        documentStartPrivacyHandlers.remove(tabId)?.let { runCatching { it.remove() } }
        lastPasswordSubmitAtByTab.remove(tabId)
        earlyInjectedUrlByTab.remove(tabId)
        appliedHostPolicyKeyByTab.remove(tabId)
        desktopRewriteCountByTab.remove(tabId)
        pageStartTimestamps.remove(tabId)
        mediaActiveTabIds.remove(tabId)
        pool.remove(tabId)?.let { wv ->
            pendingReaderChecks.remove(tabId)?.let { wv.removeCallbacks(it) }
            val wasIncognito = wv.tag == INCOGNITO_TAG
            (wv.parent as? ViewGroup)?.removeView(wv)
            wv.stopLoading()
            if (wasIncognito) {
                wv.clearCache(true)
                wv.clearFormData()
                wv.clearSslPreferences()
            }
            wv.clearHistory()
            wv.destroy()
        }
    }

    fun purgeIncognitoSessionData() {
        runCatching {
            val hostsToPurge = incognitoVisitedHosts.toList()
            incognitoVisitedHosts.clear()

            if (isMultiProfileIsolationSupported) {
                // True Chromium Multi-Profile cleanup: wipe & delete the isolated Incognito profile
                val store = ProfileStore.getInstance()
                store.getProfile(INCOGNITO_PROFILE_NAME)?.let { profile ->
                    runCatching {
                        profile.cookieManager.removeAllCookies(null)
                        profile.cookieManager.flush()
                    }
                    runCatching { profile.webStorage.deleteAllData() }
                    runCatching { profile.geolocationPermissions.clearAll() }
                }
                // Only succeeds once all WebViews bound to this profile are destroyed
                runCatching { store.deleteProfile(INCOGNITO_PROFILE_NAME) }
            } else {
                // Fallback for older WebViews without MULTI_PROFILE: wipe visited origins & session cookies
                val storage = WebStorage.getInstance()
                hostsToPurge.forEach { host ->
                    storage.deleteOrigin("https://$host")
                    storage.deleteOrigin("http://$host")
                }
                CookieManager.getInstance().removeSessionCookies(null)
                CookieManager.getInstance().flush()
                @Suppress("DEPRECATION")
                WebViewDatabase.getInstance(context).clearFormData()
                WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
                CookieManager.getInstance().setAcceptCookie(true)
            }

            pool.values.filter { it.tag == INCOGNITO_TAG }.forEach { wv ->
                wv.clearCache(true)
                wv.clearFormData()
                wv.clearHistory()
                wv.clearSslPreferences()
            }
        }
    }

    fun clearAllBrowserCacheAndCookies(clearCookies: Boolean = true) {
        pool.values.forEach { it.clearCache(true) }
        if (clearCookies) {
            runCatching {
                CookieManager.getInstance().removeAllCookies(null)
                CookieManager.getInstance().flush()
                WebStorage.getInstance().deleteAllData()
            }
        }
    }

    fun clearSiteDataForHost(host: String) {
        val cleanHost = SwiftShieldEngine.normalizeHost(host)
        if (cleanHost.isBlank()) return
        val candidateHosts = buildSet {
            add(cleanHost)
            if (cleanHost.startsWith("www.")) {
                add(cleanHost.removePrefix("www."))
            } else {
                add("www.$cleanHost")
            }
        }
        val origins = candidateHosts.flatMap { h -> listOf("https://$h", "http://$h") }
        runCatching {
            val storage = WebStorage.getInstance()
            origins.forEach { origin -> storage.deleteOrigin(origin) }
            expireCookiesForOrigins(CookieManager.getInstance(), origins, candidateHosts)
            if (isMultiProfileIsolationSupported) {
                ProfileStore.getInstance().getProfile(INCOGNITO_PROFILE_NAME)?.let { profile ->
                    origins.forEach { origin -> runCatching { profile.webStorage.deleteOrigin(origin) } }
                    expireCookiesForOrigins(profile.cookieManager, origins, candidateHosts)
                }
            }
        }
        pool.values.forEach { wv ->
            val current = SwiftShieldEngine.normalizeHost(wv.url.orEmpty())
            if (current.isNotBlank() && current in candidateHosts) {
                wv.clearCache(false)
                wv.reload()
            }
        }
    }

    private fun expireCookiesForOrigins(cm: CookieManager, origins: List<String>, hosts: Set<String>) {
        runCatching {
            for (origin in origins) {
                val rawCookies = cm.getCookie(origin) ?: continue
                rawCookies.split(';').forEach { pair ->
                    val name = pair.substringBefore('=').trim()
                    if (name.isNotEmpty()) {
                        cm.setCookie(origin, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
                        hosts.forEach { h ->
                            cm.setCookie(origin, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Domain=$h; Path=/")
                            cm.setCookie(origin, "$name=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Domain=.$h; Path=/")
                        }
                    }
                }
            }
            cm.flush()
        }
    }

    fun getCookiesForSite(urlOrHost: String): List<com.fevro.browser.viewmodel.SiteCookieEntry> {
        val host = SwiftShieldEngine.normalizeHost(urlOrHost)
        if (host.isBlank()) return emptyList()
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return emptyList()
        val origins = linkedSetOf(
            "https://$host",
            "https://www.$host",
            "http://$host"
        )
        val merged = linkedMapOf<String, String>()
        origins.forEach { origin ->
            val raw = runCatching { cm.getCookie(origin) }.getOrNull()
            parseCookieHeader(raw).forEach { entry ->
                merged.putIfAbsent(entry.name, entry.value)
            }
        }
        return merged.entries
            .map { (name, value) -> com.fevro.browser.viewmodel.SiteCookieEntry(name = name, value = value) }
            .sortedBy { it.name.lowercase(java.util.Locale.US) }
    }

    fun deleteCookieForSite(urlOrHost: String, cookieName: String) {
        val host = SwiftShieldEngine.normalizeHost(urlOrHost)
        val cleanName = cookieName.trim()
        if (host.isBlank() || cleanName.isEmpty()) return
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
        val baseHost = host.removePrefix("www.")
        val hosts = linkedSetOf(host, baseHost, "www.$baseHost")
        val origins = hosts.flatMap { listOf("https://$it", "http://$it") }
        runCatching {
            origins.forEach { origin ->
                cm.setCookie(origin, "$cleanName=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/")
                hosts.forEach { h ->
                    cm.setCookie(origin, "$cleanName=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Domain=$h; Path=/")
                    cm.setCookie(origin, "$cleanName=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Domain=.$h; Path=/")
                }
            }
            cm.flush()
        }
    }

    fun clearCookiesForSite(urlOrHost: String) {
        val host = SwiftShieldEngine.normalizeHost(urlOrHost)
        if (host.isBlank()) return
        val cm = runCatching { CookieManager.getInstance() }.getOrNull() ?: return
        val baseHost = host.removePrefix("www.")
        val hosts = linkedSetOf(host, baseHost, "www.$baseHost")
        val origins = hosts.flatMap { listOf("https://$it", "http://$it") }
        expireCookiesForOrigins(cm, origins, hosts)
    }

    fun readSelectedText(tabId: String, onResult: (String) -> Unit) {
        val wv = pool[tabId] ?: run { onResult(""); return }
        wv.evaluateJavascript("(function(){return window.getSelection?window.getSelection().toString():'';})()") { raw ->
            val text = if (raw.isNullOrBlank() || raw == "null") {
                ""
            } else {
                runCatching { JSONObject("{\"v\":$raw}").optString("v", "") }
                    .getOrElse { raw.trim().removeSurrounding("\"") }
            }
            onResult(text.trim())
        }
    }

    fun highlightQuoteOnPage(tabId: String, quote: String, onResult: (Boolean) -> Unit) {
        val wv = pool[tabId] ?: run { onResult(false); return }
        val js = com.fevro.browser.data.SiteNoteStore.buildHighlightQuoteOnPageJs(quote)
        wv.evaluateJavascript(js) { raw ->
            onResult(raw?.contains("highlighted") == true)
        }
    }

    fun setLocalStorageItem(tabId: String, key: String, value: String, onComplete: () -> Unit) {
        val wv = pool[tabId] ?: run { onComplete(); return }
        val k = JSONObject.quote(key)
        val v = JSONObject.quote(value)
        wv.evaluateJavascript("(function(){try{localStorage.setItem($k,$v);}catch(e){}})();") {
            onComplete()
        }
    }

    fun removeStorageItem(tabId: String, area: String, key: String, onComplete: () -> Unit) {
        val wv = pool[tabId] ?: run { onComplete(); return }
        val k = JSONObject.quote(key)
        val js = when (area) {
            "local" -> "(function(){try{localStorage.removeItem($k);}catch(e){}})();"
            "session" -> "(function(){try{sessionStorage.removeItem($k);}catch(e){}})();"
            "cookie" -> "(function(){try{document.cookie=$k+'=; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Path=/';}catch(e){}})();"
            else -> ""
        }
        if (js.isEmpty()) {
            onComplete()
            return
        }
        wv.evaluateJavascript(js) { onComplete() }
    }

    fun clearOriginWebStorage(tabId: String, onComplete: () -> Unit) {
        val wv = pool[tabId] ?: run { onComplete(); return }
        wv.evaluateJavascript("(function(){try{localStorage.clear();sessionStorage.clear();}catch(e){}})();") {
            onComplete()
        }
    }

    fun hibernateTab(tabId: String): Boolean {
        val existed = pool.containsKey(tabId)
        if (existed) {
            destroyTab(tabId)
        }
        return existed
    }

    fun activePoolCount(): Int = pool.size

    fun setAutoScroll(tabId: String, active: Boolean, speedMultiplier: Float, reverse: Boolean) {
        val wv = pool[tabId] ?: return
        val js = TabMemorySaver.buildAutoScrollScript(
            active = active,
            speedMultiplier = speedMultiplier,
            reverse = reverse
        )
        wv.evaluateJavascript(js, null)
    }

    fun destroyAll() {
        pool.keys.toList().forEach { destroyTab(it) }
        prewarmedWebView?.destroy()
        prewarmedWebView = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun createRawWebView(): WebView {
        val useDark = shouldUseDarkWebContext(currentPrefs)
        val mutableContext = MutableContextWrapper(buildWebViewContext(useDark))
        return BackgroundAudioWebView(mutableContext, initialDarkTheme = useDark).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            setBackgroundColor(if (useDark) 0xFF0B101B.toInt() else 0xFFFFFFFF.toInt())
            // On virtualized/emulated GPUs without a DRM render node, use software layer compositing
            // to avoid EGL/Mesa rendernode failures; real devices retain full hardware acceleration.
            setLayerType(
                if (currentPrefs.hardwareAcceleration && !isEmulatedGpu) View.LAYER_TYPE_NONE else View.LAYER_TYPE_SOFTWARE,
                null
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, isEmulatedGpu)
            }
            isFocusable = true
            isFocusableInTouchMode = true
            overScrollMode = View.OVER_SCROLL_NEVER
            onTextSelectionAction = { action, selectedText ->
                listener.onTextSelectionAction(action, selectedText)
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun applySettingsToWebView(
        webView: WebView,
        prefs: BrowserPreferencesState,
        isIncognito: Boolean,
        isDesktopMode: Boolean,
        textZoomPercent: Int
    ) {
        val s = webView.settings
        s.javaScriptEnabled = prefs.javaScriptEnabled
        s.javaScriptCanOpenWindowsAutomatically = false
        s.setSupportMultipleWindows(true)
        // Strict WebView security lockdown: block local filesystem & content provider access
        s.allowFileAccess = false
        s.allowContentAccess = false
        @Suppress("DEPRECATION")
        s.allowFileAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        s.allowUniversalAccessFromFileURLs = false
        @Suppress("DEPRECATION")
        s.saveFormData = !isIncognito && prefs.saveFormAutofill
        s.setGeolocationEnabled(prefs.allowGeolocationGlobally)

        // True Multi-Profile Incognito isolates DOM storage & cookies inside its own profile;
        // on older WebViews without MULTI_PROFILE, strictly disable DOM storage in Incognito.
        val isolatedIncognito = isIncognito && isMultiProfileIsolationSupported
        s.domStorageEnabled = (!isIncognito || isolatedIncognito) && prefs.domStorageEnabled
        @Suppress("DEPRECATION")
        s.databaseEnabled = (!isIncognito || isolatedIncognito) && prefs.domStorageEnabled
        s.cacheMode = when {
            isIncognito -> WebSettings.LOAD_NO_CACHE
            prefs.webCacheMode == WebCacheMode.PREFER_CACHE -> WebSettings.LOAD_CACHE_ELSE_NETWORK
            prefs.webCacheMode == WebCacheMode.NO_CACHE -> WebSettings.LOAD_NO_CACHE
            else -> WebSettings.LOAD_DEFAULT
        }
        val allowZoom = prefs.supportPinchZoom || prefs.forceEnableZoom
        s.builtInZoomControls = allowZoom
        s.displayZoomControls = false
        s.setSupportZoom(allowZoom)
        s.textZoom = textZoomPercent.coerceIn(50, 200)
        s.mixedContentMode = when (prefs.mixedContentPolicy) {
            MixedContentPolicy.NEVER_ALLOW -> WebSettings.MIXED_CONTENT_NEVER_ALLOW
            MixedContentPolicy.COMPATIBILITY -> WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        }
        s.mediaPlaybackRequiresUserGesture = prefs.requireUserGestureForMedia

        // Image loading policy for speed / data saving
        when (prefs.imageLoadingPolicy) {
            ImageLoadingPolicy.ALWAYS, ImageLoadingPolicy.LAZY_OPTIMIZED -> {
                s.loadsImagesAutomatically = true
                s.blockNetworkImage = false
            }
            ImageLoadingPolicy.BLOCK_IMAGES -> {
                s.loadsImagesAutomatically = false
                s.blockNetworkImage = true
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { s.safeBrowsingEnabled = prefs.safeBrowsingWarningsEnabled }
        }
        syncWebViewDarkContext(webView, shouldUseDarkWebContext(prefs))
        val forceDarkOverride = isForceDarkOverride(prefs)
        val darkWebEnabled = isEffectiveDarkWebPage(prefs)
        // Explicit WebSettingsCompat.setForceDark + strategy to force websites into dark theme regardless of site CSS
        if (isWebViewFeatureSupported(WebViewFeature.FORCE_DARK)) {
            runCatching {
                @Suppress("DEPRECATION")
                val mode = if (forceDarkOverride || darkWebEnabled) {
                    WebSettingsCompat.FORCE_DARK_ON
                } else {
                    WebSettingsCompat.FORCE_DARK_OFF
                }
                @Suppress("DEPRECATION")
                WebSettingsCompat.setForceDark(s, mode)
            }
        }
        if (isWebViewFeatureSupported(WebViewFeature.FORCE_DARK_STRATEGY)) {
            runCatching {
                @Suppress("DEPRECATION")
                val strategy = if (forceDarkOverride) {
                    WebSettingsCompat.DARK_STRATEGY_USER_AGENT_DARKENING_ONLY
                } else {
                    WebSettingsCompat.DARK_STRATEGY_PREFER_WEB_THEME_OVER_USER_AGENT_DARKENING
                }
                @Suppress("DEPRECATION")
                WebSettingsCompat.setForceDarkStrategy(s, strategy)
            }
        }
        // Pair with Jetpack WebKit algorithmic darkening for Android 13+ (API 33+)
        if (isWebViewFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            runCatching {
                WebSettingsCompat.setAlgorithmicDarkeningAllowed(s, darkWebEnabled)
            }
        }
        val enableOffscreenPreRaster = prefs.hardwareAcceleration && !isEmulatedGpu
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            runCatching { s.offscreenPreRaster = enableOffscreenPreRaster }
        }
        if (isWebViewFeatureSupported(WebViewFeature.OFF_SCREEN_PRERASTER)) {
            runCatching { WebSettingsCompat.setOffscreenPreRaster(s, enableOffscreenPreRaster) }
        }
        // Use LAYER_TYPE_NONE on real hardware GPUs so Activity's GPU pipeline composites WebView
        // tiles directly; fall back to LAYER_TYPE_SOFTWARE on virtualized/emulated GPUs lacking DRM render nodes.
        webView.setLayerType(
            if (prefs.hardwareAcceleration && !isEmulatedGpu) View.LAYER_TYPE_NONE else View.LAYER_TYPE_SOFTWARE,
            null
        )

        runCatching {
            val cm = cookieManagerFor(isIncognito)
            cm.setAcceptCookie(!isIncognito || isolatedIncognito)
            cm.setAcceptThirdPartyCookies(
                webView,
                (!isIncognito || isolatedIncognito) && !prefs.blockThirdPartyCookies
            )
        }

        applyUserAgentAndViewport(webView, isDesktopMode)
    }

    private fun applyUserAgentAndViewport(webView: WebView, isDesktopMode: Boolean) {
        val s = webView.settings
        val prefs = currentPrefs
        val profile = prefs.userAgentProfile
        val effectiveDesktop = isDesktopMode ||
            profile == UserAgentProfile.DESKTOP_LINUX ||
            profile == UserAgentProfile.DESKTOP_WINDOWS ||
            profile == UserAgentProfile.DESKTOP_MACOS
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
        if (effectiveDesktop) {
            s.builtInZoomControls = true
            s.displayZoomControls = false
            s.setSupportZoom(true)
        }
        s.userAgentString = BrowserEngineGuards.resolveUserAgentForProfile(
            profile = profile,
            customUserAgent = prefs.customUserAgent,
            isDesktopMode = isDesktopMode,
            defaultSystemUa = defaultSystemUserAgent
        )
        if (!effectiveDesktop) {
            webView.setInitialScale(0)
        }
        if (isWebViewFeatureSupported(WebViewFeature.USER_AGENT_METADATA)) {
            runCatching {
                val metadata = when {
                    profile == UserAgentProfile.DESKTOP_WINDOWS -> UserAgentMetadata.Builder()
                        .setMobile(false)
                        .setPlatform("Windows")
                        .setPlatformVersion("15.0.0")
                        .setArchitecture("x86")
                        .setBitness(64)
                        .setModel("")
                        .setFullVersion(chromiumFullVersion)
                        .build()
                    profile == UserAgentProfile.DESKTOP_MACOS -> UserAgentMetadata.Builder()
                        .setMobile(false)
                        .setPlatform("macOS")
                        .setPlatformVersion("14.6.0")
                        .setArchitecture("arm")
                        .setBitness(64)
                        .setModel("")
                        .setFullVersion(chromiumFullVersion)
                        .build()
                    effectiveDesktop -> UserAgentMetadata.Builder()
                        .setMobile(false)
                        .setPlatform("Linux")
                        .setPlatformVersion("6.6.0")
                        .setArchitecture("x86")
                        .setBitness(64)
                        .setModel("")
                        .setFullVersion(chromiumFullVersion)
                        .build()
                    profile == UserAgentProfile.SAFARI_IPHONE -> UserAgentMetadata.Builder()
                        .setMobile(true)
                        .setPlatform("iOS")
                        .setPlatformVersion("18.0")
                        .setModel("iPhone")
                        .setFullVersion(chromiumFullVersion)
                        .build()
                    else -> UserAgentMetadata.Builder()
                        .setMobile(true)
                        .setPlatform("Android")
                        .setPlatformVersion(Build.VERSION.RELEASE ?: "15")
                        .setModel(Build.MODEL ?: "")
                        .setFullVersion(chromiumFullVersion)
                        .build()
                }
                WebSettingsCompat.setUserAgentMetadata(s, metadata)
            }
        }
    }

    private fun attachClients(webView: WebView, tabId: String, isIncognito: Boolean) {
        syncDocumentStartPrivacyScript(tabId, webView)

        // Main-frame-only scoped native messaging channel via AndroidX WebKit WebMessageListener
        // (prevents third-party iframes or untrusted page scripts from spoofing credentials, media, or shield events)
        if (isWebViewFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            runCatching {
                // Note: AndroidX WebKit OriginMatcher requires "*" for general-purpose browsers
                // visiting arbitrary origins (patterns like "https://*" throw IllegalArgumentException).
                // Security is enforced strictly inside the callback below via per-navigation random nonce,
                // isMainFrame, payload bounds, canonical origin matching against WebView.url, and rate limits.
                WebViewCompat.addWebMessageListener(
                    webView,
                    NATIVE_MESSAGE_CHANNEL,
                    setOf("*")
                ) { view, message, sourceOrigin, isMainFrame, _ ->
                    // Strictly reject all messages originating from subframes/iframes or sandboxed local files
                    if (!isMainFrame || tabId in sandboxedLocalTabIds) return@addWebMessageListener
                    val payload = message.data ?: return@addWebMessageListener
                    if (payload.length > MAX_NATIVE_MESSAGE_CHARS) return@addWebMessageListener
                    val json = runCatching { JSONObject(payload) }.getOrNull() ?: return@addWebMessageListener
                    val expectedNonce = bridgeNonceByTab[tabId]
                    val incomingNonce = json.optString("nonce")
                    if (expectedNonce.isNullOrBlank() || incomingNonce != expectedNonce) {
                        return@addWebMessageListener
                    }
                    val originScheme = sourceOrigin.scheme?.lowercase().orEmpty()
                    val originHost = SwiftShieldEngine.normalizeHost(sourceOrigin.toString())
                    val verifiedWebOrigin = canonicalWebOrigin(sourceOrigin)
                    if (verifiedWebOrigin == null || originScheme !in setOf("http", "https") || originHost.isBlank() || originHost == "local-file.invalid") {
                        return@addWebMessageListener
                    }

                    when (json.optString("type")) {
                        "password_form" -> {
                            if (isIncognito || originScheme != "https") return@addWebMessageListener
                            val verifiedSourceOrigin = canonicalHttpsOrigin(sourceOrigin) ?: return@addWebMessageListener
                            // Never trust JSON-supplied url; validate sourceOrigin on UI thread against the real WebView URL
                            view.post {
                                val realUrl = view.url?.takeIf { it.startsWith("https://", ignoreCase = true) }
                                    ?: return@post
                                val realOrigin = canonicalHttpsOrigin(runCatching { Uri.parse(realUrl) }.getOrNull())
                                    ?: return@post
                                if (realOrigin != verifiedSourceOrigin) return@post
                                val trackedUrl = currentPageUrlByTab[tabId]
                                if (!trackedUrl.isNullOrBlank()) {
                                    val trackedOrigin = canonicalHttpsOrigin(runCatching { Uri.parse(trackedUrl) }.getOrNull())
                                    if (trackedOrigin != null && trackedOrigin != verifiedSourceOrigin) return@post
                                }
                                listener.onLoginFormDetected(tabId, realUrl)
                            }
                        }
                        "password_submit" -> {
                            if (isIncognito || originScheme != "https") return@addWebMessageListener
                            val verifiedSourceOrigin = canonicalHttpsOrigin(sourceOrigin) ?: return@addWebMessageListener
                            val safePass = json.optString("password").take(512)
                            val safeUser = json.optString("username").trim().take(256)
                            if (safePass.length < 2) return@addWebMessageListener
                            val now = SystemClock.elapsedRealtime()
                            val prevPrompt = lastPasswordSubmitAtByTab[tabId] ?: 0L
                            if (now - prevPrompt < 2000L) return@addWebMessageListener
                            lastPasswordSubmitAtByTab[tabId] = now
                            // Never trust JSON-supplied url; always bind credentials strictly to the real verified WebView URL
                            view.post {
                                val realUrl = view.url?.takeIf { it.startsWith("https://", ignoreCase = true) }
                                    ?: return@post
                                val realOrigin = canonicalHttpsOrigin(runCatching { Uri.parse(realUrl) }.getOrNull())
                                    ?: return@post
                                if (realOrigin != verifiedSourceOrigin) return@post
                                val trackedUrl = currentPageUrlByTab[tabId]
                                if (!trackedUrl.isNullOrBlank()) {
                                    val trackedOrigin = canonicalHttpsOrigin(runCatching { Uri.parse(trackedUrl) }.getOrNull())
                                    if (trackedOrigin != null && trackedOrigin != verifiedSourceOrigin) return@post
                                }
                                listener.onLoginCredentialsCaptured(
                                    tabId = tabId,
                                    originUrl = realUrl,
                                    username = safeUser,
                                    password = safePass
                                )
                            }
                        }
                        "ad_blocked" -> {
                            val counter = adBlockedCountByTab.computeIfAbsent(tabId) { AtomicInteger(0) }
                            if (counter.incrementAndGet() > MAX_AD_BLOCKED_REPORTS_PER_NAV) return@addWebMessageListener
                            val rawSource = json.optString("source").take(64)
                            val safeSource = rawSource.replace(Regex("[^a-zA-Z0-9._-]"), "").ifBlank { "script-ad" }
                            view.post {
                                val realOrigin = canonicalWebOrigin(runCatching { Uri.parse(view.url.orEmpty()) }.getOrNull())
                                if (realOrigin != verifiedWebOrigin) return@post
                                val pageHost = currentHostByTab[tabId].orEmpty()
                                listener.onTrackerEvent(
                                    tabId = tabId,
                                    pageHost = pageHost,
                                    requestUrl = "shield://$safeSource",
                                    decision = TrackerBlockDecision(
                                        blocked = true,
                                        isKnownTrackerOrAd = true,
                                        trackerHost = safeSource,
                                        company = "Page Script Filter",
                                        category = TrackerCategory.ADVERTISING,
                                        reason = "Cosmetic / script shield"
                                    )
                                )
                            }
                        }
                        "media_state" -> {
                            val safeState = json.optString("state").lowercase()
                            if (safeState !in ALLOWED_MEDIA_STATES) return@addWebMessageListener
                            val now = SystemClock.elapsedRealtime()
                            if (safeState != "ended") {
                                val prevMedia = lastMediaStateAtByTab[tabId] ?: 0L
                                if (now - prevMedia < 120L) return@addWebMessageListener
                            }
                            lastMediaStateAtByTab[tabId] = now
                            val safeTitle = json.optString("title").trim().take(120)
                            val safeSub = json.optString("subtitle").trim().take(80)
                            val isVideo = json.optBoolean("isVideo", false)
                            val videoWidth = json.optInt("videoWidth", 0).coerceIn(0, 8192)
                            val videoHeight = json.optInt("videoHeight", 0).coerceIn(0, 8192)
                            view.post {
                                val realOrigin = canonicalWebOrigin(runCatching { Uri.parse(view.url.orEmpty()) }.getOrNull())
                                if (realOrigin != verifiedWebOrigin) return@post
                                val isPlaying = safeState == "playing"
                                val isEnded = safeState == "ended"
                                if (isPlaying) {
                                    mediaActiveTabIds.add(tabId)
                                    val allowBgPlayback = currentPrefs.backgroundAudioEnabled
                                    (view as? BackgroundAudioWebView)?.keepPlayingInBackground = allowBgPlayback
                                    if (allowBgPlayback && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        runCatching { view.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT, false) }
                                    }
                                } else if (isEnded) {
                                    mediaActiveTabIds.remove(tabId)
                                    (view as? BackgroundAudioWebView)?.keepPlayingInBackground = false
                                }
                                listener.onWebMediaStateChanged(
                                    tabId = tabId,
                                    isPlaying = isPlaying,
                                    isEnded = isEnded,
                                    title = safeTitle,
                                    subtitle = safeSub,
                                    isVideo = isVideo,
                                    videoWidth = videoWidth,
                                    videoHeight = videoHeight
                                )
                            }
                        }
                        "zapper_pick" -> {
                            val rawSelector = json.optString("selector", "").trim().take(240)
                            val safeSelector = if (rawSelector.isEmpty()) "" else ElementZapperScripts.sanitizeCssSelector(rawSelector).orEmpty()
                            val matchCount = json.optInt("matchCount", 0).coerceIn(0, 9999)
                            val hiddenCount = json.optInt("hiddenCount", 0).coerceIn(0, 999)
                            view.post {
                                val realOrigin = canonicalWebOrigin(runCatching { Uri.parse(view.url.orEmpty()) }.getOrNull())
                                if (realOrigin != verifiedWebOrigin) return@post
                                listener.onElementZapperSelection(
                                    tabId = tabId,
                                    selector = safeSelector,
                                    matchCount = matchCount,
                                    hiddenCount = hiddenCount
                                )
                            }
                        }
                    }
                }
            }
        }

        webView.setFindListener { activeMatchOrdinal, numberOfMatches, isDoneCounting ->
            if (isDoneCounting) {
                listener.onFindResult(tabId, activeMatchOrdinal, numberOfMatches)
            }
        }

        var lastScrollY = 0
        webView.setOnScrollChangeListener { _, _, scrollY, _, _ ->
            listener.onWebScrollChanged(tabId, scrollY)
            val delta = scrollY - lastScrollY
            if (delta > 20 && scrollY > 64) {
                listener.onScrollDirectionChanged(true)
                lastScrollY = scrollY
            } else if (delta < -16 || scrollY <= 20) {
                listener.onScrollDirectionChanged(false)
                lastScrollY = scrollY
            }
        }

        webView.setOnLongClickListener {
            val hit = webView.hitTestResult
            val extra = hit.extra
            when (hit.type) {
                WebView.HitTestResult.SRC_ANCHOR_TYPE -> {
                    if (!extra.isNullOrBlank()) {
                        listener.onContextMenuRequested(ContextMenuPayload(url = extra, isImage = false))
                        return@setOnLongClickListener true
                    }
                }
                WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE -> {
                    // hit.extra holds the <img> src, NOT the wrapping <a> href. Ask Chromium for the real href.
                    val hrefHandler = Handler(Looper.getMainLooper()) { msg ->
                        val anchorUrl = msg.data?.getString("url")
                            ?.takeIf { it.isNotBlank() }
                            ?: msg.data?.getString("src")
                        if (!anchorUrl.isNullOrBlank()) {
                            val isOnlyImage = anchorUrl == extra
                            listener.onContextMenuRequested(
                                ContextMenuPayload(url = anchorUrl, isImage = isOnlyImage)
                            )
                        }
                        true
                    }
                    val hrefMsg = hrefHandler.obtainMessage()
                    webView.requestFocusNodeHref(hrefMsg)
                    return@setOnLongClickListener true
                }
                WebView.HitTestResult.IMAGE_TYPE -> {
                    if (!extra.isNullOrBlank()) {
                        listener.onContextMenuRequested(ContextMenuPayload(url = extra, isImage = true))
                        return@setOnLongClickListener true
                    }
                }
            }
            false
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            listener.onDownloadRequested(url, userAgent, contentDisposition, mimeType)
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                listener.onProgressChanged(tabId, newProgress)
                // Early single-pass DOM injection once initial document begins parsing
                val activeUrl = view?.url
                if (newProgress >= 15 && !activeUrl.isNullOrBlank() && activeUrl.startsWith("http")) {
                    if (earlyInjectedUrlByTab[tabId] != activeUrl) {
                        earlyInjectedUrlByTab[tabId] = activeUrl
                        injectEarlyScripts(view, tabId, activeUrl)
                    }
                }
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    listener.onTitleChanged(tabId, title)
                }
            }

            override fun onConsoleMessage(consoleMessage: android.webkit.ConsoleMessage?): Boolean {
                if (consoleMessage != null) {
                    val msg = consoleMessage.message().orEmpty()
                    if (msg.isNotBlank()) {
                        val level = when (consoleMessage.messageLevel()) {
                            android.webkit.ConsoleMessage.MessageLevel.ERROR -> DevConsoleLevel.ERROR
                            android.webkit.ConsoleMessage.MessageLevel.WARNING -> DevConsoleLevel.WARN
                            android.webkit.ConsoleMessage.MessageLevel.TIP -> DevConsoleLevel.INFO
                            else -> DevConsoleLevel.LOG
                        }
                        listener.onConsoleMessageLogged(
                            tabId = tabId,
                            level = level,
                            message = msg.take(2_000),
                            source = consoleMessage.sourceId().orEmpty().take(200),
                            lineNumber = consoleMessage.lineNumber()
                        )
                    }
                }
                return super.onConsoleMessage(consoleMessage)
            }

            override fun onCreateWindow(
                view: WebView?,
                isDialog: Boolean,
                isUserGesture: Boolean,
                resultMsg: android.os.Message?
            ): Boolean {
                val pageHost = currentHostByTab[tabId]
                val popupOverride = pageHost?.let { sitePermissionsByHost[it]?.popupsPolicy }
                val blockPopups = when (popupOverride) {
                    SitePermissionPolicy.ALLOW -> false
                    SitePermissionPolicy.BLOCK -> true
                    else -> currentPrefs.shieldEnabledGlobally &&
                        currentPrefs.blockPopupsAndRedirects &&
                        shieldEngine.isSiteProtected(pageHost)
                }

                // Always block background / non-user-gesture scripted popups when popup blocker is active
                if (blockPopups && !isUserGesture) {
                    listener.onPopupOrRedirectBlocked(tabId, view?.url.orEmpty())
                    return false
                }

                // Always prefer WebViewTransport for user-initiated popups / target="_blank" links
                // (especially image-wrapped anchors <a><img></a> where hitTestResult.extra wrongly returns the image src).
                val transport = resultMsg?.obj as? WebView.WebViewTransport
                if (isUserGesture && transport != null) {
                    val tempWebView = WebView(context).apply {
                        if (isEmulatedGpu) {
                            setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                        }
                        settings.javaScriptEnabled = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.domStorageEnabled = false
                    }
                    var consumed = false
                    val cleanup = Runnable {
                        if (!consumed) {
                            consumed = true
                            runCatching {
                                tempWebView.stopLoading()
                                tempWebView.destroy()
                            }
                        }
                    }
                    fun dispatchResolvedTarget(v: WebView?, destUri: Uri?, hasGesture: Boolean): Boolean {
                        val destUrl = destUri?.toString().orEmpty()
                        val destScheme = destUri?.scheme?.lowercase().orEmpty()
                        if (destUrl.isBlank() || destUrl.equals("about:blank", ignoreCase = true)) {
                            return false
                        }
                        if (!consumed) {
                            consumed = true
                            mainHandler.removeCallbacks(cleanup)
                            if (destScheme == "http" || destScheme == "https") {
                                handleNewWindowUrl(tabId, destUrl, pageHost, blockPopups, isIncognito)
                            } else {
                                handleExternalNavigation(
                                    tabId = tabId,
                                    view = pool[tabId],
                                    uri = destUri,
                                    rawUrl = destUrl,
                                    scheme = destScheme,
                                    hasGesture = hasGesture,
                                    pageHost = pageHost
                                )
                            }
                            mainHandler.post {
                                runCatching {
                                    v?.stopLoading()
                                    v?.destroy()
                                }
                            }
                        }
                        return true
                    }
                    tempWebView.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(v: WebView?, req: WebResourceRequest?): Boolean {
                            return dispatchResolvedTarget(v, req?.url, req?.hasGesture() ?: true)
                        }

                        override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                            if (!url.isNullOrBlank() && !url.equals("about:blank", ignoreCase = true)) {
                                dispatchResolvedTarget(v, runCatching { Uri.parse(url) }.getOrNull(), true)
                            }
                        }
                    }
                    mainHandler.postDelayed(cleanup, 8000L)
                    transport.webView = tempWebView
                    resultMsg.sendToTarget()
                    return true
                }

                // Fallback only when no WebViewTransport is available.
                // Never use hitTestResult.extra for SRC_IMAGE_ANCHOR_TYPE because it returns the image src, not the anchor href.
                val hit = view?.hitTestResult
                if (hit?.type == WebView.HitTestResult.SRC_ANCHOR_TYPE) {
                    val targetUrl = hit.extra
                    if (!targetUrl.isNullOrBlank() && (targetUrl.startsWith("http://", true) || targetUrl.startsWith("https://", true))) {
                        handleNewWindowUrl(tabId, targetUrl, pageHost, blockPopups, isIncognito)
                        return false
                    }
                } else if (hit?.type == WebView.HitTestResult.SRC_IMAGE_ANCHOR_TYPE && view != null) {
                    val hrefHandler = Handler(Looper.getMainLooper()) { msg ->
                        val anchorUrl = msg.data?.getString("url").orEmpty()
                        if (anchorUrl.startsWith("http://", true) || anchorUrl.startsWith("https://", true)) {
                            handleNewWindowUrl(tabId, anchorUrl, pageHost, blockPopups, isIncognito)
                        }
                        true
                    }
                    val hrefMsg: Message = hrefHandler.obtainMessage()
                    view.requestFocusNodeHref(hrefMsg)
                    return false
                }

                if (blockPopups) {
                    listener.onPopupOrRedirectBlocked(tabId, view?.url.orEmpty())
                }
                return false
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                val req = request ?: return
                val originUri = req.origin ?: runCatching { Uri.parse(webView.url.orEmpty()) }.getOrNull()
                val isHttpsOrigin = originUri?.scheme.equals("https", ignoreCase = true)
                val host = SwiftShieldEngine.normalizeHost(originUri?.toString() ?: webView.url.orEmpty())
                val sitePerm = sitePermissionsByHost[host]
                val resources = req.resources.toSet()
                val wantsCamera = PermissionRequest.RESOURCE_VIDEO_CAPTURE in resources
                val wantsMic = PermissionRequest.RESOURCE_AUDIO_CAPTURE in resources

                val kinds = buildList {
                    if (wantsCamera) add(SitePermissionKind.CAMERA)
                    if (wantsMic) add(SitePermissionKind.MICROPHONE)
                }

                if (kinds.isEmpty()) {
                    // Non-hardware resources (e.g., EME/protected media) are only allowed over HTTPS
                    val filtered = BrowserEngineGuards.filterApprovedWebPermissions(
                        requestedResources = req.resources,
                        cameraAllowed = false,
                        micAllowed = false,
                        isHttpsOrigin = isHttpsOrigin
                    )
                    if (filtered.isNotEmpty()) {
                        req.grant(filtered)
                    } else {
                        req.deny()
                    }
                    return
                }

                val cameraAllowed = wantsCamera && sitePerm?.cameraPolicy == SitePermissionPolicy.ALLOW
                val micAllowed = wantsMic && sitePerm?.microphonePolicy == SitePermissionPolicy.ALLOW
                val anyBlocked = (wantsCamera && sitePerm?.cameraPolicy == SitePermissionPolicy.BLOCK) ||
                    (wantsMic && sitePerm?.microphonePolicy == SitePermissionPolicy.BLOCK)
                if (anyBlocked) {
                    // Grant only the already-allowed subset if any, otherwise deny completely
                    val partialApproved = BrowserEngineGuards.filterApprovedWebPermissions(
                        requestedResources = req.resources,
                        cameraAllowed = cameraAllowed,
                        micAllowed = micAllowed,
                        isHttpsOrigin = isHttpsOrigin
                    )
                    if (partialApproved.isNotEmpty()) {
                        req.grant(partialApproved)
                    } else {
                        req.deny()
                    }
                    return
                }

                val allAllowed = (!wantsCamera || cameraAllowed) && (!wantsMic || micAllowed)
                if (allAllowed) {
                    val approvedResources = BrowserEngineGuards.filterApprovedWebPermissions(
                        requestedResources = req.resources,
                        cameraAllowed = cameraAllowed,
                        micAllowed = micAllowed,
                        isHttpsOrigin = isHttpsOrigin
                    )
                    if (approvedResources.isNotEmpty()) {
                        req.grant(approvedResources)
                    } else {
                        req.deny()
                    }
                    return
                }

                val resourcesIfApproved = BrowserEngineGuards.filterApprovedWebPermissions(
                    requestedResources = req.resources,
                    cameraAllowed = wantsCamera,
                    micAllowed = wantsMic,
                    isHttpsOrigin = isHttpsOrigin
                )
                if (resourcesIfApproved.isEmpty()) {
                    req.deny()
                    return
                }

                pendingWebPermissionRequests.remove(tabId)?.second?.let { runCatching { it.deny() } }
                val promptId = java.util.UUID.randomUUID().toString()
                pendingWebPermissionRequests[tabId] = Triple(promptId, req, resourcesIfApproved)
                listener.onSitePermissionPromptRequested(
                    PendingSitePermissionPrompt(
                        id = promptId,
                        host = host.ifBlank { "This website" },
                        requestedKinds = kinds
                    )
                )
            }

            override fun onGeolocationPermissionsShowPrompt(
                origin: String?,
                callback: GeolocationPermissions.Callback?
            ) {
                val cb = callback ?: return
                val safeOrigin = origin.orEmpty()
                if (!currentPrefs.allowGeolocationGlobally || !BrowserEngineGuards.isAllowedGeolocationOrigin(safeOrigin)) {
                    cb.invoke(safeOrigin, false, false)
                    return
                }
                val host = SwiftShieldEngine.normalizeHost(safeOrigin)
                when (sitePermissionsByHost[host]?.locationPolicy) {
                    SitePermissionPolicy.BLOCK -> cb.invoke(safeOrigin, false, false)
                    SitePermissionPolicy.ALLOW -> cb.invoke(safeOrigin, true, false)
                    else -> {
                        pendingGeolocationCallbacks.remove(tabId)?.let { (_, oldOrigin, oldCb) ->
                            runCatching { oldCb.invoke(oldOrigin, false, false) }
                        }
                        val promptId = java.util.UUID.randomUUID().toString()
                        pendingGeolocationCallbacks[tabId] = Triple(promptId, safeOrigin, cb)
                        listener.onSitePermissionPromptRequested(
                            PendingSitePermissionPrompt(
                                id = promptId,
                                host = host.ifBlank { "This website" },
                                requestedKinds = listOf(SitePermissionKind.LOCATION)
                            )
                        )
                    }
                }
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                val callback = filePathCallback ?: return false
                // Cancel any previous unfinished chooser on this tab so HTML <input type="file"> never locks up
                pendingFilePathCallbacks.remove(tabId)?.second?.let { stale ->
                    runCatching { stale.onReceiveValue(null) }
                }
                val requestId = java.util.UUID.randomUUID().toString()
                pendingFilePathCallbacks[tabId] = requestId to callback
                val rawTypes = fileChooserParams?.acceptTypes
                    ?.map { it.trim() }
                    ?.filter { it.isNotEmpty() }
                    .orEmpty()
                val allowMultiple = fileChooserParams?.mode == FileChooserParams.MODE_OPEN_MULTIPLE
                val isCaptureEnabled = fileChooserParams?.isCaptureEnabled == true
                val title = fileChooserParams?.title?.toString().orEmpty()
                listener.onFileChooserRequested(
                    PendingFileChooserRequest(
                        id = requestId,
                        acceptTypes = rawTypes,
                        allowMultiple = allowMultiple,
                        isCaptureEnabled = isCaptureEnabled,
                        title = title
                    )
                )
                return true
            }

            override fun onJsAlert(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                val res = result ?: return false
                pendingJsResults.remove(tabId)?.second?.let { runCatching { it.cancel() } }
                val id = java.util.UUID.randomUUID().toString()
                pendingJsResults[tabId] = id to res
                val host = SwiftShieldEngine.normalizeHost(url ?: view?.url.orEmpty())
                listener.onWebDialogRequested(
                    PendingWebDialog.JsAlert(
                        id = id,
                        host = host,
                        message = message.orEmpty()
                    )
                )
                return true
            }

            override fun onJsConfirm(
                view: WebView?,
                url: String?,
                message: String?,
                result: JsResult?
            ): Boolean {
                val res = result ?: return false
                pendingJsResults.remove(tabId)?.second?.let { runCatching { it.cancel() } }
                val id = java.util.UUID.randomUUID().toString()
                pendingJsResults[tabId] = id to res
                val host = SwiftShieldEngine.normalizeHost(url ?: view?.url.orEmpty())
                listener.onWebDialogRequested(
                    PendingWebDialog.JsConfirm(
                        id = id,
                        host = host,
                        message = message.orEmpty()
                    )
                )
                return true
            }

            override fun onJsPrompt(
                view: WebView?,
                url: String?,
                message: String?,
                defaultValue: String?,
                result: JsPromptResult?
            ): Boolean {
                val res = result ?: return false
                pendingJsPromptResults.remove(tabId)?.second?.let { runCatching { it.cancel() } }
                val id = java.util.UUID.randomUUID().toString()
                pendingJsPromptResults[tabId] = id to res
                val host = SwiftShieldEngine.normalizeHost(url ?: view?.url.orEmpty())
                listener.onWebDialogRequested(
                    PendingWebDialog.JsPrompt(
                        id = id,
                        host = host,
                        message = message.orEmpty(),
                        defaultValue = defaultValue.orEmpty()
                    )
                )
                return true
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                if (view != null && callback != null) {
                    listener.onFullscreenShow(view, callback)
                }
            }

            override fun onHideCustomView() {
                listener.onFullscreenHide()
            }
        }

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val uri = request?.url ?: return false
                val rawUrl = uri.toString()
                val scheme = uri.scheme?.lowercase().orEmpty()
                // Always block dangerous internal/script schemes
                if (BrowserEngineGuards.isBlockedNavigationScheme(scheme)) {
                    return true
                }
                if (scheme != "http" && scheme != "https") {
                    handleExternalNavigation(
                        tabId = tabId,
                        view = view,
                        uri = uri,
                        rawUrl = rawUrl,
                        scheme = scheme,
                        hasGesture = request.hasGesture(),
                        pageHost = currentHostByTab[tabId]
                    )
                    return true
                }

                if (request.isForMainFrame) {
                    val isDesktopMode = (view?.getTag(DESKTOP_TAG_KEY) as? Boolean) ?: false
                    if (currentPrefs.safeBrowsingWarningsEnabled && rawUrl !in bypassedSafeBrowsingUrls) {
                        val localThreat = SafeBrowsingGuard.evaluateUrl(rawUrl)
                        if (localThreat != null) {
                            view?.stopLoading()
                            listener.onSafeBrowsingThreat(tabId, localThreat)
                            return true
                        }
                    }

                    val pageHost = currentHostByTab[tabId]
                    val destHost = SwiftShieldEngine.normalizeHost(rawUrl)
                    if (view != null && destHost.isNotBlank()) {
                        applyHostPermissionsToWebView(tabId, view, destHost, isIncognito)
                    }
                    if (isIncognito && destHost.isNotBlank()) {
                        incognitoVisitedHosts.add(destHost)
                    }
                    // Block popunder / ad-redirect hijacks on protected sites (respecting per-site popup override)
                    val popupOverride = pageHost?.let { sitePermissionsByHost[it]?.popupsPolicy }
                    val shouldCheckPopups = popupOverride != SitePermissionPolicy.ALLOW
                    if (shouldCheckPopups && shieldEngine.isPopupOrAdRedirect(rawUrl, pageHost)) {
                        listener.onPopupOrRedirectBlocked(tabId, rawUrl)
                        return true
                    }

                    // If a server intentionally redirects our auto-upgraded HTTPS request back to HTTP,
                    // remember the host bypass for this session and let HTTP load to avoid ERR_TOO_MANY_REDIRECTS.
                    if (rawUrl.startsWith("http://", ignoreCase = true) &&
                        request.isRedirect &&
                        wasTabHttpsUpgraded(tabId, rawUrl)
                    ) {
                        if (destHost.isNotBlank()) {
                            bypassedHttpsUpgradeHosts.add(destHost)
                        }
                        httpsUpgradedHostsByTab.remove(tabId)
                        currentHostByTab[tabId] = destHost
                        currentPageUrlByTab[tabId] = rawUrl
                        return false
                    }

                    // Upgrade public HTTP -> HTTPS when HTTPS-First is enabled (preserve local LAN/router IPs & per-host session bypasses)
                    var nextUrl = maybeUpgradeToHttps(tabId, rawUrl)

                    // Prevent sites from silently bouncing Desktop Mode back to mobile subdomains (with loop guard)
                    if (isDesktopMode && BrowserEngineGuards.isMobileSubdomainHost(destHost)) {
                        val prev = desktopRewriteCountByTab[tabId]
                        val attempts = if (prev != null && prev.first == destHost) prev.second else 0
                        if (attempts < 2) {
                            val rewritten = BrowserEngineGuards.rewriteUrlForDesktopMode(nextUrl, desktopEnabled = true)
                            if (rewritten != nextUrl) {
                                desktopRewriteCountByTab[tabId] = destHost to (attempts + 1)
                                nextUrl = rewritten
                            }
                        }
                    }

                    // Strip tracking query parameters (utm_*, fbclid, gclid, etc.)
                    val sanitized = shieldEngine.sanitizeTrackingParameters(nextUrl)
                    if (sanitized.strippedCount > 0) {
                        nextUrl = sanitized.cleanUrl
                        listener.onTrackingParamsStripped(tabId, sanitized.strippedCount)
                    }

                    if (nextUrl != rawUrl) {
                        val nextHost = SwiftShieldEngine.normalizeHost(nextUrl)
                        if (nextHost.isNotBlank()) currentHostByTab[tabId] = nextHost
                        currentPageUrlByTab[tabId] = nextUrl
                        view?.let { loadUrlWithOptionalHeaders(it, nextUrl) }
                        return true
                    }
                }
                return false
            }

            override fun shouldInterceptRequest(
                view: WebView?,
                request: WebResourceRequest?
            ): WebResourceResponse? {
                val req = request ?: return null
                val uri = req.url ?: return null
                val urlStr = uri.toString()
                val scheme = uri.scheme.orEmpty().lowercase()
                val shouldLog = scheme == "http" || scheme == "https"
                val pageHost = currentHostByTab[tabId]
                val reqHost = uri.host.orEmpty().lowercase()
                val method = req.method?.takeIf { it.isNotBlank() } ?: "GET"
                val accept = runCatching { req.requestHeaders?.get("Accept") }.getOrNull()

                if (!req.isForMainFrame && BrowserEngineGuards.isBlockedSubresourceScheme(uri.scheme)) {
                    if (shouldLog) {
                        listener.onNetworkRequestLogged(
                            tabId,
                            DevNetworkEntry(
                                method = method,
                                url = urlStr,
                                host = reqHost,
                                path = DevNetworkClassifier.extractDisplayPath(urlStr),
                                resourceType = DevNetworkClassifier.classifyResourceType(urlStr, false, accept),
                                outcome = DevNetworkOutcome.BLOCKED_SCHEME,
                                isThirdParty = DevNetworkClassifier.isThirdParty(reqHost, pageHost),
                                reason = "Blocked scheme"
                            )
                        )
                    }
                    return shieldEngine.emptyForbiddenResponse()
                }
                if (req.isForMainFrame) {
                    if (shouldLog) {
                        listener.onNetworkRequestLogged(
                            tabId,
                            DevNetworkEntry(
                                method = method,
                                url = urlStr,
                                host = reqHost,
                                path = DevNetworkClassifier.extractDisplayPath(urlStr),
                                resourceType = DevNetworkResourceType.DOCUMENT,
                                outcome = DevNetworkOutcome.ALLOWED,
                                isThirdParty = false
                            )
                        )
                    }
                    return null
                }
                val decision = shieldEngine.evaluateRequest(uri, pageHost, pageHostAlreadyNormalized = true)
                if (decision.isKnownTrackerOrAd) {
                    listener.onTrackerEvent(tabId, pageHost.orEmpty(), urlStr, decision)
                }
                if (shouldLog) {
                    listener.onNetworkRequestLogged(
                        tabId,
                        DevNetworkEntry(
                            method = method,
                            url = urlStr,
                            host = reqHost,
                            path = DevNetworkClassifier.extractDisplayPath(urlStr),
                            resourceType = DevNetworkClassifier.classifyResourceType(urlStr, false, accept),
                            outcome = if (decision.blocked) DevNetworkOutcome.BLOCKED_TRACKER else DevNetworkOutcome.ALLOWED,
                            isThirdParty = DevNetworkClassifier.isThirdParty(reqHost, pageHost),
                            reason = if (decision.blocked) decision.category.name else ""
                        )
                    )
                }
                if (decision.blocked) {
                    return shieldEngine.emptyBlockedResponse(uri)
                }
                return null
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                if (!url.isNullOrBlank()) {
                    pendingReaderChecks.remove(tabId)?.let { view?.removeCallbacks(it) }
                    val isWebUrl = url.startsWith("http://", ignoreCase = true) ||
                        url.startsWith("https://", ignoreCase = true)
                    if (isWebUrl) {
                        if (sandboxedLocalTabIds.remove(tabId)) {
                            appliedHostPolicyKeyByTab.remove(tabId)
                            view?.settings?.allowFileAccess = false
                        }
                        generateBridgeNonce(tabId)
                    } else {
                        bridgeNonceByTab.remove(tabId)
                    }
                    val normalized = SwiftShieldEngine.normalizeHost(url)
                    currentHostByTab[tabId] = normalized
                    currentPageUrlByTab[tabId] = url
                    if (view != null) {
                        applyHostPermissionsToWebView(tabId, view, normalized, isIncognito)
                    }
                    earlyInjectedUrlByTab.remove(tabId)
                    pageStartTimestamps[tabId] = SystemClock.elapsedRealtime()
                    listener.onPageStarted(tabId, url)
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val finalUrl = url.orEmpty()
                if (finalUrl.isNotBlank()) {
                    currentPageUrlByTab[tabId] = finalUrl
                    val norm = SwiftShieldEngine.normalizeHost(finalUrl)
                    if (norm.isNotBlank()) currentHostByTab[tabId] = norm
                }
                val startTime = pageStartTimestamps.remove(tabId)
                val loadTimeMs = startTime?.let { (SystemClock.elapsedRealtime() - it).coerceAtLeast(1L) }

                // Batch page-load JS injections into ONE V8 IPC call for faster page finish & lower jank
                if (view != null && finalUrl.startsWith("http") && tabId !in sandboxedLocalTabIds) {
                    val prefs = currentPrefs
                    val isDesktopMode = (view.getTag(DESKTOP_TAG_KEY) as? Boolean) ?: false
                    val alreadyInjectedEarly = earlyInjectedUrlByTab[tabId] == finalUrl
                    val pageHost = currentHostByTab[tabId] ?: SwiftShieldEngine.normalizeHost(finalUrl)
                    val isHeavyWebApp = HeavyWebAppEngine.isHeavyWebApp(pageHost, finalUrl)
                    val siteProtected = prefs.shieldEnabledGlobally && shieldEngine.isSiteProtected(pageHost)
                    val nonce = currentOrNewBridgeNonce(tabId)

                    val batchedJs = buildString(2048) {
                        if (isDesktopMode ||
                            prefs.userAgentProfile == UserAgentProfile.DESKTOP_LINUX ||
                            prefs.userAgentProfile == UserAgentProfile.DESKTOP_WINDOWS ||
                            prefs.userAgentProfile == UserAgentProfile.DESKTOP_MACOS
                        ) {
                            append(buildDesktopModeJsForCurrentProfile(includeViewportFix = true))
                            append('\n')
                        }
                        // Skip cosmetic DOM MutationObservers and performance DOM scans on heavy real-time web apps
                        // (Polymarket, Perp DEXs, GitHub Codespaces) to preserve 60fps orderbooks/editors/WebGL charts.
                        if (!isHeavyWebApp && !alreadyInjectedEarly && siteProtected && !SwiftShieldEngine.isYouTubeHost(pageHost)) {
                            if (cachedCosmeticShieldTemplateJs.isNotEmpty()) {
                                append(cachedCosmeticShieldTemplateJs.replace(NONCE_PLACEHOLDER, nonce))
                                append('\n')
                            }
                        }
                        if (!isHeavyWebApp && cachedPerformanceJs.isNotEmpty()) {
                            append(cachedPerformanceJs)
                            append('\n')
                        }
                        val hostDarkOverride = sitePermissionsByHost[pageHost]?.darkModePolicy
                        if (isEffectiveDarkForHost(prefs, pageHost) || hostDarkOverride == SitePermissionPolicy.BLOCK) {
                            val forceDarkJs = if (hostDarkOverride != null && hostDarkOverride != SitePermissionPolicy.DEFAULT) {
                                runCatching { buildForceDarkInjectionScript(prefs, pageHost) }.getOrDefault("")
                            } else {
                                cachedForceDarkJs.ifEmpty {
                                    runCatching { buildForceDarkInjectionScript(prefs) }.getOrDefault("").also {
                                        cachedForceDarkJs = it
                                    }
                                }
                            }
                            if (forceDarkJs.isNotEmpty()) {
                                append(forceDarkJs)
                                append('\n')
                            }
                        }
                        if (!isHeavyWebApp) {
                            if (prefs.backgroundAudioEnabled && !isWebViewFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
                                append(buildBackgroundAudioVisibilityShim(enabled = true))
                                append('\n')
                            }
                            append(buildMediaObserverScript(nonce))
                            append('\n')
                        }
                        if (!isWebViewFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT) && cachedPrivacyHardeningJs.isNotEmpty()) {
                            append(cachedPrivacyHardeningJs)
                            append('\n')
                        }
                        if (prefs.forceEnableZoom && !isDesktopMode && !isHeavyWebApp) {
                            append(FORCE_ENABLE_ZOOM_JS)
                            append('\n')
                        }
                        if (prefs.passwordManagerEnabled && !isIncognito && finalUrl.startsWith("https://", ignoreCase = true) &&
                            !HeavyWebAppEngine.isInteractiveWorkspaceOrChartApp(pageHost, finalUrl)
                        ) {
                            append(RenderingOptimizerScripts.buildPasswordFormObserverScript(nonce))
                            append('\n')
                        }
                        val userScriptInjection = com.fevro.browser.data.UserScriptStore.buildInjectionScript(
                            rules = userScriptRules,
                            host = pageHost
                        )
                        if (!userScriptInjection.isNullOrBlank()) {
                            append(userScriptInjection)
                            append('\n')
                        }
                        if (tabId in mutedTabIds) {
                            append(buildTabMuteScript(true))
                            append('\n')
                        }
                    }
                    if (batchedJs.isNotEmpty()) {
                        view.evaluateJavascript(batchedJs, null)
                    }

                    // Defer Reader Mode probe until after initial paint settles (skip on heavy web apps)
                    pendingReaderChecks.remove(tabId)?.let { view.removeCallbacks(it) }
                    if (isHeavyWebApp) {
                        listener.onReaderEligibilityDetected(tabId, false)
                    } else {
                        val readerProbe = Runnable {
                            pendingReaderChecks.remove(tabId)
                            if (pool[tabId] === view && currentPageUrlByTab[tabId] == finalUrl) {
                                view.evaluateJavascript(RenderingOptimizerScripts.READER_ARTICLE_DETECT_JS) { raw ->
                                    listener.onReaderEligibilityDetected(tabId, raw == "true")
                                }
                            }
                        }
                        pendingReaderChecks[tabId] = readerProbe
                        view.postDelayed(readerProbe, 220L)
                    }
                }

                listener.onPageFinished(
                    tabId = tabId,
                    url = finalUrl,
                    title = view?.title?.takeIf { it.isNotBlank() } ?: finalUrl,
                    loadTimeMs = loadTimeMs,
                    canGoBack = view?.canGoBack() ?: false,
                    canGoForward = view?.canGoForward() ?: false
                )
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    val code = error?.errorCode ?: 0
                    val desc = error?.description?.toString()?.takeIf { it.isNotBlank() }
                        ?: "Unable to reach this page"
                    val failingUrl = request.url?.toString().orEmpty()
                    val activeUrl = currentPageUrlByTab[tabId].orEmpty()
                    if (BrowserEngineGuards.shouldIgnoreMainFrameLoadError(
                            errorCode = code,
                            description = desc,
                            failingUrl = failingUrl,
                            activeUrl = activeUrl
                        )
                    ) {
                        return
                    }
                    // Silently fall back to HTTP once ONLY if Fevro itself auto-upgraded this host from HTTP
                    if (BrowserEngineGuards.isAutoHttpFallbackError(code, desc) &&
                        tryAutoHttpFallbackIfUpgraded(tabId, failingUrl, view)
                    ) {
                        return
                    }
                    listener.onPageError(tabId, desc, code, failingUrl)
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?
            ) {
                // Fail-closed SSL certificate handling: NEVER call handler.proceed() on invalid certs
                handler?.cancel()
                val failingUrl = error?.url ?: view?.url.orEmpty()
                // If Fevro itself auto-upgraded this http:// URL to https:// and the site has no valid cert,
                // silently retry the original http:// URL once instead of showing a dead SSL block screen.
                // Real https:// sites remain strictly fail-closed.
                if (tryAutoHttpFallbackIfUpgraded(tabId, failingUrl, view)) {
                    return
                }
                val reason = when (error?.primaryError) {
                    SslError.SSL_EXPIRED -> "This site's SSL security certificate has expired."
                    SslError.SSL_IDMISMATCH -> "The security certificate does not match this website's domain name."
                    SslError.SSL_UNTRUSTED -> "The certificate authority for this site is not trusted."
                    SslError.SSL_NOTYETVALID -> "This site's security certificate is not yet valid."
                    SslError.SSL_DATE_INVALID -> "The security certificate date is invalid."
                    else -> "This website presented an invalid or unsafe SSL/TLS certificate."
                }
                listener.onSslCertificateError(tabId, failingUrl, reason)
            }

            override fun onSafeBrowsingHit(
                view: WebView?,
                request: WebResourceRequest?,
                threatType: Int,
                callback: SafeBrowsingResponse?
            ) {
                val targetUrl = request?.url?.toString().orEmpty()
                if (!currentPrefs.safeBrowsingWarningsEnabled || targetUrl in bypassedSafeBrowsingUrls) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                        callback?.proceed(false)
                    }
                    return
                }
                // Hold the SafeBrowsingResponse so Fevro's full-screen warning screen controls Back to Safety vs Advanced Proceed
                if (callback != null) {
                    pendingSafeBrowsingResponses[tabId] = callback
                }
                val threat = SafeBrowsingGuard.fromWebViewThreat(targetUrl, threatType)
                listener.onSafeBrowsingThreat(tabId, threat)
            }

            override fun onReceivedHttpAuthRequest(
                view: WebView?,
                handler: HttpAuthHandler?,
                host: String?,
                realm: String?
            ) {
                val authHandler = handler ?: return
                val currentUrl = view?.url.orEmpty()
                val safeHost = host.orEmpty()
                // Refuse cleartext public-network HTTP Basic Auth and cross-origin subresource auth spoofing
                if (!BrowserEngineGuards.isAllowedHttpAuthChallenge(currentUrl, safeHost)) {
                    runCatching { authHandler.cancel() }
                    return
                }
                pendingHttpAuthHandlers.remove(tabId)?.second?.let { runCatching { it.cancel() } }
                val id = java.util.UUID.randomUUID().toString()
                pendingHttpAuthHandlers[tabId] = id to authHandler
                listener.onWebDialogRequested(
                    PendingWebDialog.HttpAuth(
                        id = id,
                        host = safeHost,
                        realm = realm.orEmpty()
                    )
                )
            }

            override fun onRenderProcessGone(
                view: WebView?,
                detail: RenderProcessGoneDetail?
            ): Boolean {
                val didCrash = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && detail != null) {
                    Api26RenderProcessHelper.didCrash(detail)
                } else {
                    true
                }
                val priorityAtExit = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && detail != null) {
                    Api26RenderProcessHelper.rendererPriorityAtExit(detail)
                } else {
                    null
                }
                // Immediately relieve RAM pressure to prevent repeat OOM renderer-kill loops
                prewarmedWebView?.let { standby ->
                    runCatching { standby.destroy() }
                    prewarmedWebView = null
                }
                evictOverflowBackgroundWebViews(protectedTabId = activeTabIdRef, maxResident = 1)

                val isBackgroundReclaim = !didCrash && tabId != activeTabIdRef
                destroyTab(tabId)
                if (!isBackgroundReclaim) {
                    com.fevro.browser.data.CrashReportManager.recordRendererCrash(
                        didCrash = didCrash,
                        rendererPriorityAtExit = priorityAtExit
                    )
                    listener.onPageError(tabId, "Page renderer restarted. Tap reload to continue.")
                }
                return true
            }
        }
    }

    private fun handleNewWindowUrl(
        tabId: String,
        targetUrl: String,
        pageHost: String?,
        blockPopups: Boolean,
        isIncognito: Boolean
    ) {
        if (blockPopups && shieldEngine.isPopupOrAdRedirect(targetUrl, pageHost)) {
            listener.onPopupOrRedirectBlocked(tabId, targetUrl)
            return
        }
        if (currentPrefs.safeBrowsingWarningsEnabled && targetUrl !in bypassedSafeBrowsingUrls) {
            val threat = SafeBrowsingGuard.evaluateUrl(targetUrl)
            if (threat != null) {
                listener.onSafeBrowsingThreat(tabId, threat)
                return
            }
        }
        val upgraded = maybeUpgradeToHttps(null, targetUrl)
        val sanitized = shieldEngine.sanitizeTrackingParameters(upgraded)
        if (sanitized.strippedCount > 0) {
            listener.onTrackingParamsStripped(tabId, sanitized.strippedCount)
        }
        listener.onOpenNewTabUrl(sanitized.cleanUrl, isIncognito)
    }

    private fun buildSafeExternalIntent(
        rawUrl: String,
        uri: Uri,
        scheme: String
    ): Pair<Intent?, String?> {
        var fallbackUrl: String? = null
        val intent = runCatching {
            val built = if (scheme == "intent") {
                val parsed = Intent.parseUri(rawUrl, Intent.URI_INTENT_SCHEME)
                fallbackUrl = BrowserEngineGuards.sanitizeExternalFallbackUrl(
                    parsed.getStringExtra("browser_fallback_url")
                )
                if (parsed.action != null && parsed.action != Intent.ACTION_VIEW) {
                    return@runCatching null
                }
                val embeddedScheme = parsed.data?.scheme?.lowercase().orEmpty()
                if (embeddedScheme.isNotEmpty() && BrowserEngineGuards.isBlockedNavigationScheme(embeddedScheme)) {
                    return@runCatching null
                }
                if (parsed.`package`?.equals(context.packageName, ignoreCase = true) == true) {
                    return@runCatching null
                }
                parsed.apply {
                    action = Intent.ACTION_VIEW
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    component = null
                    selector = null
                    clipData = null
                    flags = flags and (
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                            Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
                        ).inv()
                }
            } else {
                Intent(Intent.ACTION_VIEW, uri).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    clipData = null
                }
            }
            built.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            built
        }.getOrNull()
        return intent to fallbackUrl
    }

    private fun handleExternalNavigation(
        tabId: String,
        view: WebView?,
        uri: Uri?,
        rawUrl: String,
        scheme: String,
        hasGesture: Boolean,
        pageHost: String?
    ) {
        if (uri == null || BrowserEngineGuards.isBlockedNavigationScheme(scheme)) return
        if (!hasGesture) return
        if (!BrowserEngineGuards.isAllowedExternalAppScheme(scheme)) {
            listener.onExternalAppUnavailable(tabId, scheme)
            return
        }
        val (safeIntent, fallbackUrl) = buildSafeExternalIntent(rawUrl, uri, scheme)
        if (safeIntent == null) {
            if (!fallbackUrl.isNullOrBlank()) {
                loadExternalFallbackInternally(tabId, view, fallbackUrl, pageHost)
            } else {
                listener.onExternalAppUnavailable(tabId, scheme)
            }
            return
        }
        if (currentPrefs.openLinksInExternalApps) {
            val launched = runCatching {
                context.startActivity(safeIntent)
                true
            }.getOrDefault(false)
            if (!launched) {
                if (!fallbackUrl.isNullOrBlank()) {
                    loadExternalFallbackInternally(tabId, view, fallbackUrl, pageHost)
                } else {
                    listener.onExternalAppUnavailable(tabId, scheme)
                }
            }
        } else {
            listener.onExternalAppPromptRequested(
                PendingExternalAppPrompt(
                    tabId = tabId,
                    rawUrl = rawUrl,
                    scheme = scheme,
                    displayLabel = BrowserEngineGuards.describeExternalScheme(scheme),
                    fallbackUrl = fallbackUrl
                )
            )
        }
    }

    fun openExternalAppUrl(
        tabId: String,
        rawUrl: String,
        scheme: String,
        fallbackUrl: String?
    ): Boolean {
        val uri = runCatching { Uri.parse(rawUrl) }.getOrNull() ?: return false
        if (BrowserEngineGuards.isBlockedNavigationScheme(scheme) ||
            !BrowserEngineGuards.isAllowedExternalAppScheme(scheme)
        ) {
            return false
        }
        val (safeIntent, parsedFallback) = buildSafeExternalIntent(rawUrl, uri, scheme)
        val effectiveFallback = BrowserEngineGuards.sanitizeExternalFallbackUrl(fallbackUrl) ?: parsedFallback
        val launched = safeIntent?.let { intent ->
            runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
        } ?: false
        if (!launched && !effectiveFallback.isNullOrBlank()) {
            loadExternalFallbackInternally(tabId, pool[tabId], effectiveFallback, currentHostByTab[tabId])
            return true
        }
        if (!launched) {
            listener.onExternalAppUnavailable(tabId, scheme)
        }
        return launched
    }

    fun loadExternalFallbackUrl(tabId: String, fallbackUrl: String) {
        val safe = BrowserEngineGuards.sanitizeExternalFallbackUrl(fallbackUrl) ?: return
        loadExternalFallbackInternally(tabId, pool[tabId], safe, currentHostByTab[tabId])
    }

    private fun loadExternalFallbackInternally(
        tabId: String,
        view: WebView?,
        safeFallback: String,
        pageHost: String?
    ) {
        val popupOverride = pageHost?.let { sitePermissionsByHost[it]?.popupsPolicy }
        if (popupOverride != SitePermissionPolicy.ALLOW &&
            shieldEngine.isPopupOrAdRedirect(safeFallback, pageHost)
        ) {
            listener.onPopupOrRedirectBlocked(tabId, safeFallback)
            return
        }
        val upgradedFallback = maybeUpgradeToHttps(tabId, safeFallback)
        val sanitizedFallback = shieldEngine.sanitizeTrackingParameters(upgradedFallback)
        if (sanitizedFallback.strippedCount > 0) {
            listener.onTrackingParamsStripped(tabId, sanitizedFallback.strippedCount)
        }
        val finalFallback = sanitizedFallback.cleanUrl
        val threat = if (currentPrefs.safeBrowsingWarningsEnabled && finalFallback !in bypassedSafeBrowsingUrls) {
            SafeBrowsingGuard.evaluateUrl(finalFallback)
        } else {
            null
        }
        if (threat != null) {
            listener.onSafeBrowsingThreat(tabId, threat)
        } else {
            view?.let { loadUrlWithOptionalHeaders(it, finalFallback) }
        }
    }

    private fun injectEarlyScripts(view: WebView?, tabId: String, pageUrl: String) {
        if (view == null || tabId in sandboxedLocalTabIds) return
        val prefs = currentPrefs
        val isDesktopMode = (view.getTag(DESKTOP_TAG_KEY) as? Boolean) ?: false
        val pageHost = currentHostByTab[tabId] ?: SwiftShieldEngine.normalizeHost(pageUrl)
        val isHeavyWebApp = HeavyWebAppEngine.isHeavyWebApp(pageHost, pageUrl)
        val siteProtected = prefs.shieldEnabledGlobally && shieldEngine.isSiteProtected(pageHost)
        val nonce = currentOrNewBridgeNonce(tabId)

        val script = buildString(1024) {
            if (isDesktopMode ||
                prefs.userAgentProfile == UserAgentProfile.DESKTOP_LINUX ||
                prefs.userAgentProfile == UserAgentProfile.DESKTOP_WINDOWS ||
                prefs.userAgentProfile == UserAgentProfile.DESKTOP_MACOS
            ) {
                append(buildDesktopModeJsForCurrentProfile(includeViewportFix = true))
                append('\n')
            }
            if (!isHeavyWebApp && siteProtected && !SwiftShieldEngine.isYouTubeHost(pageHost)) {
                if (cachedCosmeticShieldTemplateJs.isNotEmpty()) {
                    append(cachedCosmeticShieldTemplateJs.replace(NONCE_PLACEHOLDER, nonce))
                    append('\n')
                }
            }
        }
        if (script.isNotEmpty()) {
            view.evaluateJavascript(script, null)
        }
    }

    private fun unquoteJsJson(raw: String?): String? {
        if (raw.isNullOrBlank() || raw == "null") return null
        return runCatching {
            JSONObject("{\"v\":$raw}").getString("v")
        }.getOrElse { raw.trim('"') }
    }

    private fun isPrivateLanHost(host: String): Boolean {
        return BrowserEngineGuards.isPrivateOrLoopbackHost(host)
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private object Api26RenderProcessHelper {
        fun didCrash(detail: RenderProcessGoneDetail): Boolean = detail.didCrash()
        fun rendererPriorityAtExit(detail: RenderProcessGoneDetail): Int = detail.rendererPriorityAtExit()
    }

    @RequiresApi(Build.VERSION_CODES.O_MR1)
    private object Api27SafeBrowsingHelper {
        fun proceed(response: Any, report: Boolean) {
            (response as? SafeBrowsingResponse)?.proceed(report)
        }

        fun backToSafety(response: Any, report: Boolean) {
            (response as? SafeBrowsingResponse)?.backToSafety(report)
        }
    }

    companion object {
        fun parseCookieHeader(raw: String?): List<com.fevro.browser.viewmodel.SiteCookieEntry> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.split(';')
                .mapNotNull { part ->
                    val eqIdx = part.indexOf('=')
                    if (eqIdx <= 0) return@mapNotNull null
                    val name = part.substring(0, eqIdx).trim()
                    if (name.isEmpty()) return@mapNotNull null
                    val value = part.substring(eqIdx + 1).trim()
                    com.fevro.browser.viewmodel.SiteCookieEntry(name = name, value = value)
                }
        }
        private const val MAX_RESIDENT_WEBVIEWS = 6
        private const val NATIVE_MESSAGE_CHANNEL = "FevroNativeChannel"
        private const val NORMAL_TAG = "normal"
        private const val INCOGNITO_TAG = "incognito"
        private const val INCOGNITO_PROFILE_NAME = "FevroIncognitoProfile"
        private const val DESKTOP_TAG_KEY = 0x5A010001
        private const val ZOOM_TAG_KEY = 0x5A010002

        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
        const val MOBILE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

        private const val FORCE_ENABLE_ZOOM_JS =
            "(function(){try{var m=document.querySelector('meta[name=\"viewport\"]');if(m){m.setAttribute('content','width=device-width, initial-scale=1.0, maximum-scale=5.0, user-scalable=yes');}}catch(e){}})();"

        private const val ENTER_PIP_VIDEO_JS =
            "(function(){try{" +
                "function pickVideo(){" +
                "var vids=Array.from(document.querySelectorAll('video'));" +
                "return vids.find(function(e){return !e.paused&&!e.ended&&!e.muted&&e.volume>0&&e.readyState>0&&e.videoWidth>0;})||" +
                "vids.find(function(e){return !e.paused&&!e.ended&&e.readyState>0&&e.videoWidth>0;})||" +
                "vids.find(function(e){return e.readyState>0&&e.videoWidth>0;})||vids[0];}" +
                "function applyPip(){" +
                "var v=document.querySelector('video[data-fevro-pip=\"1\"]')||pickVideo();" +
                "if(!v)return;" +
                "if(typeof window.__fevroPipScrollY==='undefined'){window.__fevroPipScrollX=window.scrollX||0;window.__fevroPipScrollY=window.scrollY||0;}" +
                "document.querySelectorAll('[data-fevro-pip-anc]').forEach(function(el){el.removeAttribute('data-fevro-pip-anc');});" +
                "v.setAttribute('data-fevro-pip','1');" +
                "if(!v.hasAttribute('data-fevro-prev-style')){v.setAttribute('data-fevro-prev-style',v.getAttribute('style')||'');}" +
                "var p=v.parentElement;" +
                "while(p&&p!==document.documentElement){p.setAttribute('data-fevro-pip-anc','1');p=p.parentElement;}" +
                "if(document.documentElement)document.documentElement.setAttribute('data-fevro-pip-anc','1');" +
                "var st=document.getElementById('__fevro_pip_css')||document.createElement('style');" +
                "st.id='__fevro_pip_css';" +
                "st.textContent=" +
                "'html[data-fevro-pip-anc=\"1\"],body[data-fevro-pip-anc=\"1\"]{margin:0!important;padding:0!important;width:100%!important;height:100%!important;max-width:100%!important;max-height:100%!important;overflow:hidden!important;background:#000!important;}'+" +
                "'body[data-fevro-pip-anc=\"1\"] *:not([data-fevro-pip=\"1\"]):not([data-fevro-pip-anc=\"1\"]){display:none!important;}'+" +
                "'[data-fevro-pip-anc=\"1\"]{position:static!important;transform:none!important;-webkit-transform:none!important;filter:none!important;backdrop-filter:none!important;perspective:none!important;contain:none!important;clip:auto!important;clip-path:none!important;overflow:visible!important;width:100%!important;height:100%!important;max-width:none!important;max-height:none!important;min-width:0!important;min-height:0!important;margin:0!important;padding:0!important;border:0!important;inset:auto!important;will-change:auto!important;background:#000!important;}'+" +
                "'video[data-fevro-pip=\"1\"]{position:fixed!important;inset:0!important;top:0!important;left:0!important;right:0!important;bottom:0!important;width:100%!important;height:100%!important;min-width:100%!important;min-height:100%!important;max-width:100%!important;max-height:100%!important;transform:none!important;-webkit-transform:none!important;margin:0!important;padding:0!important;border:0!important;object-fit:contain!important;object-position:center center!important;background:#000!important;display:block!important;visibility:visible!important;opacity:1!important;z-index:2147483647!important;}';" +
                "(document.head||document.documentElement).appendChild(st);" +
                "window.scrollTo(0,0);" +
                "if(v.paused&&!v.ended){try{v.play().catch(function(){});}catch(_){}}" +
                "}" +
                "applyPip();" +
                "if(window.__fevroPipResize){window.removeEventListener('resize',window.__fevroPipResize);}" +
                "window.__fevroPipResize=function(){applyPip();};" +
                "window.addEventListener('resize',window.__fevroPipResize);" +
                "if(window.__fevroPipTimer)clearTimeout(window.__fevroPipTimer);" +
                "window.__fevroPipTimer=setTimeout(applyPip,180);" +
                "}catch(e){}})();"

        private const val EXIT_PIP_VIDEO_JS =
            "(function(){try{" +
                "if(window.__fevroPipTimer){clearTimeout(window.__fevroPipTimer);window.__fevroPipTimer=null;}" +
                "if(window.__fevroPipResize){window.removeEventListener('resize',window.__fevroPipResize);window.__fevroPipResize=null;}" +
                "var st=document.getElementById('__fevro_pip_css');if(st)st.remove();" +
                "document.querySelectorAll('[data-fevro-pip-anc]').forEach(function(el){el.removeAttribute('data-fevro-pip-anc');});" +
                "document.querySelectorAll('video[data-fevro-pip=\"1\"]').forEach(function(v){" +
                "var prev=v.getAttribute('data-fevro-prev-style');" +
                "if(prev!==null){if(prev)v.setAttribute('style',prev);else v.removeAttribute('style');v.removeAttribute('data-fevro-prev-style');}" +
                "v.removeAttribute('data-fevro-pip');" +
                "});" +
                "if(typeof window.__fevroPipScrollY==='number'){window.scrollTo(window.__fevroPipScrollX||0,window.__fevroPipScrollY);delete window.__fevroPipScrollX;delete window.__fevroPipScrollY;}" +
                "}catch(e){}})();"

        private const val HEX_CHARS = "0123456789abcdef"
        private const val NONCE_PLACEHOLDER = "__FEVRO_BRIDGE_NONCE__"
        private const val MAX_AD_BLOCKED_REPORTS_PER_NAV = 30

        /**
         * Keeps YouTube, YouTube Music, Twitch, Spotify Web, SoundCloud, and other HTML5 media sites
         * playing audio seamlessly when switching tabs, pressing Home, or locking the screen by
         * keeping Page Visibility reporting 'visible' while audible media is active or transitioning.
         */
        private fun buildBackgroundAudioVisibilityShim(enabled: Boolean): String {
            return "(function(){try{" +
                "window.__fevroBgAudioAllowed=$enabled;" +
                "if(window!==window.top||window.__fevroBgVisHooked)return;" +
                "window.__fevroBgVisHooked=true;" +
                "window.__fevroMediaLastActiveAt=window.__fevroMediaLastActiveAt||0;" +
                "function hasActiveMedia(){" +
                "if(!window.__fevroBgAudioAllowed)return false;" +
                "var now=Date.now();" +
                "if(now-window.__fevroMediaLastActiveAt<8000)return true;" +
                "var els=document.querySelectorAll('video,audio');" +
                "for(var i=0;i<els.length;i++){var e=els[i];if(!e.paused&&!e.ended&&!e.muted&&e.volume>0){window.__fevroMediaLastActiveAt=now;return true;}}" +
                "return false;}" +
                "var docProto=typeof Document!=='undefined'?Document.prototype:null;" +
                "var origHiddenDesc=(docProto&&Object.getOwnPropertyDescriptor(docProto,'hidden'))||Object.getOwnPropertyDescriptor(document,'hidden');" +
                "var origStateDesc=(docProto&&Object.getOwnPropertyDescriptor(docProto,'visibilityState'))||Object.getOwnPropertyDescriptor(document,'visibilityState');" +
                "try{Object.defineProperty(document,'hidden',{configurable:true,get:function(){return hasActiveMedia()?false:(origHiddenDesc&&origHiddenDesc.get?origHiddenDesc.get.call(document):false);}});}catch(e){}" +
                "try{Object.defineProperty(document,'webkitHidden',{configurable:true,get:function(){return hasActiveMedia()?false:document.hidden;}});}catch(e){}" +
                "try{Object.defineProperty(document,'visibilityState',{configurable:true,get:function(){return hasActiveMedia()?'visible':(origStateDesc&&origStateDesc.get?origStateDesc.get.call(document):'visible');}});}catch(e){}" +
                "try{Object.defineProperty(document,'webkitVisibilityState',{configurable:true,get:function(){return hasActiveMedia()?'visible':document.visibilityState;}});}catch(e){}" +
                "function blockVis(ev){if(hasActiveMedia()){ev.stopImmediatePropagation();}}" +
                "['visibilitychange','webkitvisibilitychange','mozvisibilitychange'].forEach(function(evt){" +
                "document.addEventListener(evt,blockVis,true);" +
                "window.addEventListener(evt,blockVis,true);" +
                "});" +
                "document.addEventListener('playing',function(e){if(e.target&&(e.target.tagName==='AUDIO'||e.target.tagName==='VIDEO')){window.__fevroMediaLastActiveAt=Date.now();}},true);" +
                "document.addEventListener('timeupdate',function(e){var t=e.target;if(t&&(t.tagName==='AUDIO'||t.tagName==='VIDEO')&&!t.paused&&!t.ended&&!t.muted&&t.volume>0){window.__fevroMediaLastActiveAt=Date.now();}},true);" +
                "}catch(e){}})();"
        }

        private fun buildMediaObserverScript(bridgeNonce: String): String {
            val safeNonce = bridgeNonce.replace("'", "")
            return "(function(){try{if(window!==window.top||window.__fevroMediaHooked)return;window.__fevroMediaHooked=true;" +
                "var NONCE='$safeNonce';" +
                "var pauseTimer=null;" +
                "var endTimer=null;" +
                "var wasPlaying=false;" +
                "function meta(){var ms=(navigator.mediaSession&&navigator.mediaSession.metadata)||null;" +
                "var t=(ms&&ms.title)||document.title||location.hostname||'Media';" +
                "var a=(ms&&ms.artist)||location.hostname||'Fevro Browser';" +
                "return [String(t),String(a)];}" +
                "function isAudiblePlaying(el){if(!el||el.paused||el.ended)return false;var audible=!el.muted&&el.volume>0;if(el.tagName==='VIDEO'){var fs=!!document.fullscreenElement;return (audible||fs)&&(el.videoWidth>0||el.readyState>=1);}return el.tagName==='AUDIO'&&audible;}" +
                "function findActiveVideo(){var vids=Array.from(document.querySelectorAll('video'));return vids.find(function(v){return isAudiblePlaying(v);})||null;}" +
                "function findAnyActiveMedia(){var all=Array.from(document.querySelectorAll('video,audio'));return all.find(function(el){return isAudiblePlaying(el);})||null;}" +
                "function notify(st,vid){if(!window.FevroNativeChannel)return;wasPlaying=(st==='playing');if(wasPlaying){window.__fevroMediaLastActiveAt=Date.now();}var m=meta();var vw=vid?(vid.videoWidth||0):0;var vh=vid?(vid.videoHeight||0):0;" +
                "window.FevroNativeChannel.postMessage(JSON.stringify({nonce:NONCE,type:'media_state',state:st,title:m[0],subtitle:m[1],isVideo:!!vid,videoWidth:vw,videoHeight:vh}));}" +
                "function clearTimers(){if(pauseTimer){clearTimeout(pauseTimer);pauseTimer=null;}if(endTimer){clearTimeout(endTimer);endTimer=null;}}" +
                "function syncNow(){var v=findActiveVideo();if(v){clearTimers();notify('playing',v);return;}" +
                "var a=findAnyActiveMedia();if(a){clearTimers();notify('playing',null);return;}" +
                "if(wasPlaying){notify('paused',null);}}" +
                "document.addEventListener('playing',function(e){if(e.target&&(e.target.tagName==='AUDIO'||e.target.tagName==='VIDEO')&&isAudiblePlaying(e.target)){clearTimers();syncNow();}},true);" +
                "document.addEventListener('volumechange',function(e){if(e.target&&(e.target.tagName==='AUDIO'||e.target.tagName==='VIDEO')){syncNow();}},true);" +
                "document.addEventListener('loadedmetadata',function(e){if(e.target&&e.target.tagName==='VIDEO'&&isAudiblePlaying(e.target)){syncNow();}},true);" +
                "document.addEventListener('pause',function(e){if(wasPlaying&&e.target&&(e.target.tagName==='AUDIO'||e.target.tagName==='VIDEO')){" +
                "if(pauseTimer)clearTimeout(pauseTimer);pauseTimer=setTimeout(function(){" +
                "if(!findAnyActiveMedia())notify('paused',null);else syncNow();},300);}},true);" +
                "document.addEventListener('ended',function(e){if(wasPlaying&&e.target&&(e.target.tagName==='AUDIO'||e.target.tagName==='VIDEO')){" +
                "window.__fevroMediaLastActiveAt=Date.now();" +
                "if(endTimer)clearTimeout(endTimer);endTimer=setTimeout(function(){" +
                "if(!findAnyActiveMedia())notify('ended',null);else syncNow();},4000);}},true);" +
                "window.addEventListener('pagehide',function(){if(wasPlaying)notify('ended',null);});" +
                "setTimeout(syncNow,120);" +
                "}catch(e){}})();"
        }

        private const val MAX_NATIVE_MESSAGE_CHARS = 16_384
        private val ALLOWED_MEDIA_STATES = setOf("playing", "paused", "ended")

        fun canonicalHttpsOrigin(uri: Uri?): String? {
            if (uri == null) return null
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            val host = uri.host?.lowercase()?.trim()?.trimEnd('.')?.takeIf { it.isNotBlank() } ?: return null
            val port = if (uri.port == -1 || uri.port == 443) 443 else uri.port
            return "https://$host:$port"
        }

        fun jsHttpsOrigin(uri: Uri?): String? {
            if (uri == null) return null
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            val host = uri.host?.lowercase()?.trim()?.trimEnd('.')?.takeIf { it.isNotBlank() } ?: return null
            return if (uri.port == -1 || uri.port == 443) "https://$host" else "https://$host:${uri.port}"
        }

        fun canonicalWebOrigin(uri: Uri?): String? {
            if (uri == null) return null
            val scheme = uri.scheme?.lowercase()?.trim() ?: return null
            if (scheme != "https" && scheme != "http") return null
            val host = uri.host?.lowercase()?.trim()?.trimEnd('.')?.takeIf { it.isNotBlank() } ?: return null
            val defaultPort = if (scheme == "https") 443 else 80
            val port = if (uri.port == -1 || uri.port == defaultPort) defaultPort else uri.port
            return "$scheme://$host:$port"
        }

        fun resolveUserAgent(isDesktopMode: Boolean): String {
            return if (isDesktopMode) DESKTOP_USER_AGENT else MOBILE_USER_AGENT
        }
    }
}

/**
 * Custom WebView subclass that keeps HTML5 audio/video playing when the app is
 * backgrounded or the screen locks while active media playback is ongoing.
 */
private class BackgroundAudioWebView(
    context: Context,
    initialDarkTheme: Boolean = false
) : WebView(context) {
    @Volatile
    var keepPlayingInBackground: Boolean = false

    @Volatile
    var isDarkThemeContext: Boolean = initialDarkTheme

    var onTextSelectionAction: ((WebTextSelectionAction, String) -> Unit)? = null

    override fun onWindowVisibilityChanged(visibility: Int) {
        if (visibility != View.VISIBLE && keepPlayingInBackground) {
            return
        }
        super.onWindowVisibilityChanged(visibility)
    }

    override fun startActionMode(callback: ActionMode.Callback?, type: Int): ActionMode? {
        if (callback == null || onTextSelectionAction == null) {
            return super.startActionMode(callback, type)
        }
        val wrapped = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && callback is ActionMode.Callback2) {
            TextSelectionCallback2(callback)
        } else {
            TextSelectionCallback(callback)
        }
        return super.startActionMode(wrapped, type)
    }

    override fun startActionMode(callback: ActionMode.Callback?): ActionMode? {
        if (callback == null || onTextSelectionAction == null) {
            return super.startActionMode(callback)
        }
        return super.startActionMode(TextSelectionCallback(callback))
    }

    private fun addCustomTextActions(menu: Menu) {
        if (menu.findItem(MENU_ID_SEARCH) == null) {
            menu.add(Menu.NONE, MENU_ID_SEARCH, 10, "Search")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        if (menu.findItem(MENU_ID_TRANSLATE) == null) {
            menu.add(Menu.NONE, MENU_ID_TRANSLATE, 11, "Translate")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        if (menu.findItem(MENU_ID_OPEN_NEW_TAB) == null) {
            menu.add(Menu.NONE, MENU_ID_OPEN_NEW_TAB, 12, "Open in new tab")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_NEVER)
        }
        if (menu.findItem(MENU_ID_SHARE) == null) {
            menu.add(Menu.NONE, MENU_ID_SHARE, 13, "Share")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
        if (menu.findItem(MENU_ID_CLIP_NOTE) == null) {
            menu.add(Menu.NONE, MENU_ID_CLIP_NOTE, 14, "Clip to Notes")
                .setShowAsAction(MenuItem.SHOW_AS_ACTION_IF_ROOM)
        }
    }

    private fun handleCustomActionItem(mode: ActionMode?, item: MenuItem?): Boolean {
        val action = when (item?.itemId) {
            MENU_ID_SEARCH -> WebTextSelectionAction.SEARCH
            MENU_ID_TRANSLATE -> WebTextSelectionAction.TRANSLATE
            MENU_ID_SHARE -> WebTextSelectionAction.SHARE
            MENU_ID_OPEN_NEW_TAB -> WebTextSelectionAction.OPEN_IN_NEW_TAB
            MENU_ID_CLIP_NOTE -> WebTextSelectionAction.CLIP_TO_NOTES
            else -> return false
        }
        evaluateJavascript("(function(){return window.getSelection?window.getSelection().toString():'';})()") { raw ->
            val selected = decodeJsString(raw).trim()
            if (selected.isNotBlank()) {
                onTextSelectionAction?.invoke(action, selected)
            }
        }
        mode?.finish()
        return true
    }

    private fun decodeJsString(raw: String?): String {
        if (raw.isNullOrBlank() || raw == "null") return ""
        return runCatching { JSONObject("{\"v\":$raw}").optString("v", "") }.getOrElse {
            raw.trim().removeSurrounding("\"")
        }
    }

    private inner class TextSelectionCallback(
        private val delegate: ActionMode.Callback
    ) : ActionMode.Callback {
        override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            val created = delegate.onCreateActionMode(mode, menu)
            if (created && menu != null) addCustomTextActions(menu)
            return created
        }

        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            val prepared = delegate.onPrepareActionMode(mode, menu)
            if (menu != null) addCustomTextActions(menu)
            return prepared
        }

        override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
            if (handleCustomActionItem(mode, item)) return true
            return delegate.onActionItemClicked(mode, item)
        }

        override fun onDestroyActionMode(mode: ActionMode?) {
            delegate.onDestroyActionMode(mode)
        }
    }

    private inner class TextSelectionCallback2(
        private val delegate: ActionMode.Callback2
    ) : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            val created = delegate.onCreateActionMode(mode, menu)
            if (created && menu != null) addCustomTextActions(menu)
            return created
        }

        override fun onPrepareActionMode(mode: ActionMode?, menu: Menu?): Boolean {
            val prepared = delegate.onPrepareActionMode(mode, menu)
            if (menu != null) addCustomTextActions(menu)
            return prepared
        }

        override fun onActionItemClicked(mode: ActionMode?, item: MenuItem?): Boolean {
            if (handleCustomActionItem(mode, item)) return true
            return delegate.onActionItemClicked(mode, item)
        }

        override fun onDestroyActionMode(mode: ActionMode?) {
            delegate.onDestroyActionMode(mode)
        }

        override fun onGetContentRect(mode: ActionMode?, view: View?, outRect: Rect?) {
            delegate.onGetContentRect(mode, view, outRect)
        }
    }

    companion object {
        private const val MENU_ID_SEARCH = 0x7F0A1001
        private const val MENU_ID_TRANSLATE = 0x7F0A1002
        private const val MENU_ID_OPEN_NEW_TAB = 0x7F0A1003
        private const val MENU_ID_SHARE = 0x7F0A1004
        private const val MENU_ID_CLIP_NOTE = 0x7F0A1005
    }
}
