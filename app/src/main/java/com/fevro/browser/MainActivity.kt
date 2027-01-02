package com.fevro.browser

import android.app.PendingIntent
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.app.SearchManager
import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.fevro.browser.data.ThemeMode
import com.fevro.browser.engine.BrowserMediaCommand
import com.fevro.browser.engine.BrowserMediaHub
import com.fevro.browser.localization.AppLanguage
import com.fevro.browser.localization.LocalAppStrings
import com.fevro.browser.localization.appStringsFor
import com.fevro.browser.ui.BrowserRootScreen
import com.fevro.browser.ui.theme.SwiftWebTheme
import com.fevro.browser.viewmodel.ActiveBottomSheet
import com.fevro.browser.viewmodel.ActiveOverlay
import com.fevro.browser.viewmodel.BrowserViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()
    private var isInPipModeState by mutableStateOf(false)
    private var pipReceiverRegistered = false

    private val pipMediaReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_PIP_REWIND_10 -> {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.SEEK_BACKWARD)
                }
                ACTION_PIP_PLAY_PAUSE -> {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.TOGGLE_PLAY_PAUSE)
                }
                ACTION_PIP_FORWARD_10 -> {
                    BrowserMediaHub.dispatchCommand(BrowserMediaCommand.SEEK_FORWARD)
                }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        applyEdgeToEdgeCutoutWindow()
        registerPipReceiver()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val fullscreenView by viewModel.fullscreenCustomView.collectAsStateWithLifecycle()
            val mediaState by BrowserMediaHub.stateFlow.collectAsStateWithLifecycle()
            val isIncognito = state.activeTab?.isIncognito == true ||
                (state.activeOverlay == ActiveOverlay.TAB_SWITCHER && state.tabSwitcherIncognitoSegment)
            val isPasswordVaultOpen = state.activeOverlay == ActiveOverlay.PASSWORDS
            val protectScreenContent = isPasswordVaultOpen ||
                (isIncognito && state.preferences.blockIncognitoScreenshots)

            LaunchedEffect(protectScreenContent) {
                if (protectScreenContent) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }
            val configuration = LocalConfiguration.current
            val selectedLanguage = remember(state.preferences.appLanguageTag) {
                AppLanguage.fromTag(state.preferences.appLanguageTag)
            }
            val effectiveLanguage = remember(selectedLanguage, configuration) {
                val deviceLocale = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    configuration.locales.get(0) ?: Locale.getDefault()
                } else {
                    @Suppress("DEPRECATION")
                    configuration.locale ?: Locale.getDefault()
                }
                AppLanguage.resolveEffective(selectedLanguage, deviceLocale)
            }
            val appStrings = remember(effectiveLanguage) { appStringsFor(effectiveLanguage) }
            val layoutDirection = if (effectiveLanguage.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

            LaunchedEffect(selectedLanguage) {
                AppLanguage.syncSystemAppLocale(this@MainActivity, selectedLanguage)
            }

            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when {
                state.preferences.themeMode == ThemeMode.DARK || state.preferences.themeMode == ThemeMode.AMOLED -> true
                state.preferences.themeMode == ThemeMode.LIGHT -> false
                else -> systemDark
            }

            LaunchedEffect(useDarkTheme) {
                val barStyle = if (useDarkTheme) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(
                        android.graphics.Color.TRANSPARENT,
                        android.graphics.Color.TRANSPARENT
                    )
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
                applyEdgeToEdgeCutoutWindow()
            }

            LaunchedEffect(state.preferences.themeMode) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val uiModeManager = getSystemService(UiModeManager::class.java)
                    val targetNightMode = when (state.preferences.themeMode) {
                        ThemeMode.DARK, ThemeMode.AMOLED -> UiModeManager.MODE_NIGHT_YES
                        ThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
                        ThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
                    }
                    runCatching { uiModeManager?.setApplicationNightMode(targetNightMode) }
                }
                viewModel.onSystemUiModeChanged()
            }

            // Keep floating PiP window RemoteActions (Rewind 10s, Play/Pause, Forward 10s),
            // dynamic video aspect ratio, and auto-enter PiP synchronized strictly with active video playback.
            val canAutoEnterPip = BrowserViewModel.evaluatePipEligibility(
                activeTab = state.activeTab,
                activeOverlay = state.activeOverlay,
                hasFullscreenView = fullscreenView != null,
                activeMediaTabId = state.activeMediaTabId,
                isWebMediaPlaying = state.isWebMediaPlaying,
                isWebVideoPlaying = state.isWebVideoPlaying
            )
            val isMediaPlaying = state.isWebMediaPlaying ||
                (mediaState.source == com.fevro.browser.engine.BrowserMediaSource.WEB_MEDIA && mediaState.isPlaying)
            val aspectRatioPair = remember(state.activeTabId, state.activeMediaTabId, state.activeVideoWidth, state.activeVideoHeight) {
                viewModel.getSafePipAspectRatio()
            }
            LaunchedEffect(canAutoEnterPip, isMediaPlaying, aspectRatioPair) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
                ) {
                    runCatching {
                        Api26PipHelper.setParams(
                            activity = this@MainActivity,
                            isPlaying = isMediaPlaying,
                            autoEnterEnabled = canAutoEnterPip,
                            aspectRatio = Rational(aspectRatioPair.first, aspectRatioPair.second)
                        )
                    }
                }
            }

            CompositionLocalProvider(
                LocalAppStrings provides appStrings,
                LocalLayoutDirection provides layoutDirection
            ) {
                SwiftWebTheme(
                    themeMode = state.preferences.themeMode,
                    useDynamicColor = state.preferences.useDynamicColor,
                    accentPreset = state.preferences.accentPreset,
                    isIncognito = isIncognito
                ) {
                    BrowserRootScreen(
                        viewModel = viewModel,
                        isInPictureInPictureMode = isInPipModeState,
                        onEnterPictureInPicture = { requestEnterPictureInPicture() }
                    )
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val state = viewModel.uiState.value
        val activeTab = state.activeTab
        val canVolumeScroll = state.preferences.volumeKeyScrollEnabled &&
            !isInPipModeState &&
            state.activeOverlay == ActiveOverlay.NONE &&
            state.activeSheet == ActiveBottomSheet.NONE &&
            activeTab != null &&
            !activeTab.isStartPage &&
            !activeTab.hasError &&
            !state.isWebMediaPlaying &&
            !state.isWebVideoPlaying
        if (canVolumeScroll &&
            (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || event.keyCode == KeyEvent.KEYCODE_VOLUME_UP)
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                viewModel.scrollActivePageByScreen(scrollDown = event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
            }
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        if (pipReceiverRegistered) {
            runCatching { unregisterReceiver(pipMediaReceiver) }
            pipReceiverRegistered = false
        }
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        applyEdgeToEdgeCutoutWindow()
        viewModel.onSystemUiModeChanged()
    }

    private fun applyEdgeToEdgeCutoutWindow() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val attrs = window.attributes
            val desiredMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            if (attrs.layoutInDisplayCutoutMode != desiredMode) {
                attrs.layoutInDisplayCutoutMode = desiredMode
                window.attributes = attrs
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
    }

    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_MODERATE ||
            level >= ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            viewModel.onMemoryPressure(level)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeState = isInPictureInPictureMode
        viewModel.onPipModeChanged(isInPictureInPictureMode)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val isPlaying = viewModel.uiState.value.isWebMediaPlaying ||
                (BrowserMediaHub.currentState.source == com.fevro.browser.engine.BrowserMediaSource.WEB_MEDIA &&
                    BrowserMediaHub.currentState.isPlaying)
            val (w, h) = viewModel.getSafePipAspectRatio()
            runCatching {
                Api26PipHelper.setParams(
                    activity = this,
                    isPlaying = isPlaying,
                    autoEnterEnabled = viewModel.shouldEnterPictureInPicture(),
                    aspectRatio = Rational(w, h)
                )
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            viewModel.shouldEnterPictureInPicture() &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching {
                val isPlaying = viewModel.uiState.value.isWebMediaPlaying ||
                    (BrowserMediaHub.currentState.source == com.fevro.browser.engine.BrowserMediaSource.WEB_MEDIA &&
                        BrowserMediaHub.currentState.isPlaying)
                val (w, h) = viewModel.getSafePipAspectRatio()
                Api26PipHelper.enter(
                    activity = this,
                    isPlaying = isPlaying,
                    autoEnterEnabled = true,
                    aspectRatio = Rational(w, h)
                )
            }
        }
    }

    fun requestEnterPictureInPicture(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            !packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            viewModel.showMessage("Picture-in-Picture is not supported on this device")
            return false
        }
        return runCatching {
            val isPlaying = viewModel.uiState.value.isWebMediaPlaying ||
                (BrowserMediaHub.currentState.source == com.fevro.browser.engine.BrowserMediaSource.WEB_MEDIA &&
                    BrowserMediaHub.currentState.isPlaying)
            val (w, h) = viewModel.getSafePipAspectRatio()
            Api26PipHelper.enter(
                activity = this,
                isPlaying = isPlaying,
                autoEnterEnabled = viewModel.shouldEnterPictureInPicture(),
                aspectRatio = Rational(w, h)
            )
            true
        }.getOrElse {
            viewModel.showMessage("Could not enter Picture-in-Picture")
            false
        }
    }

    private fun registerPipReceiver() {
        if (pipReceiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(ACTION_PIP_REWIND_10)
            addAction(ACTION_PIP_PLAY_PAUSE)
            addAction(ACTION_PIP_FORWARD_10)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                pipMediaReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            pipReceiverRegistered = true
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private object Api26PipHelper {
        fun setParams(
            activity: MainActivity,
            isPlaying: Boolean,
            autoEnterEnabled: Boolean,
            aspectRatio: Rational
        ) {
            activity.setPictureInPictureParams(build(activity, isPlaying, autoEnterEnabled, aspectRatio))
        }

        fun enter(
            activity: MainActivity,
            isPlaying: Boolean,
            autoEnterEnabled: Boolean,
            aspectRatio: Rational
        ) {
            activity.enterPictureInPictureMode(build(activity, isPlaying, autoEnterEnabled, aspectRatio))
        }

        private fun build(
            activity: MainActivity,
            isPlaying: Boolean,
            autoEnterEnabled: Boolean,
            aspectRatio: Rational
        ): PictureInPictureParams {
            val rewindIntent = PendingIntent.getBroadcast(
                activity,
                PIP_REQ_REWIND,
                Intent(ACTION_PIP_REWIND_10).setPackage(activity.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val playPauseIntent = PendingIntent.getBroadcast(
                activity,
                PIP_REQ_PLAY_PAUSE,
                Intent(ACTION_PIP_PLAY_PAUSE).setPackage(activity.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val forwardIntent = PendingIntent.getBroadcast(
                activity,
                PIP_REQ_FORWARD,
                Intent(ACTION_PIP_FORWARD_10).setPackage(activity.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val rewindAction = RemoteAction(
                Icon.createWithResource(activity, android.R.drawable.ic_media_rew),
                "Rewind 10s",
                "Rewind video 10 seconds",
                rewindIntent
            )
            val playPauseAction = RemoteAction(
                Icon.createWithResource(
                    activity,
                    if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
                ),
                if (isPlaying) "Pause" else "Play",
                if (isPlaying) "Pause video" else "Play video",
                playPauseIntent
            )
            val forwardAction = RemoteAction(
                Icon.createWithResource(activity, android.R.drawable.ic_media_ff),
                "Forward 10s",
                "Seek video forward 10 seconds",
                forwardIntent
            )

            val builder = PictureInPictureParams.Builder()
                .setAspectRatio(aspectRatio)
                .setActions(listOf(rewindAction, playPauseAction, forwardAction))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(autoEnterEnabled)
                builder.setSeamlessResizeEnabled(true)
            }
            return builder.build()
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.persistOpenTabsNow()
        viewModel.lockIncognitoIfEnabled()
        viewModel.runAutoMemorySaverPass()
        if (isFinishing) {
            viewModel.handleClearOnExitIfNeeded()
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        val action = intent?.action ?: return
        when (action) {
            ACTION_SHORTCUT_NEW_TAB,
            ACTION_SHORTCUT_INCOGNITO,
            ACTION_SHORTCUT_READING_LIST -> {
                viewModel.handleLauncherShortcut(action)
            }
            ACTION_WIDGET_SEARCH,
            ACTION_WIDGET_VOICE_SEARCH,
            ACTION_WIDGET_QR_SCANNER,
            ACTION_WIDGET_BOOKMARKS -> {
                viewModel.handleWidgetAction(action)
            }
            ACTION_OPEN_DOWNLOADS -> {
                viewModel.openDownloads()
            }
            Intent.ACTION_WEB_SEARCH -> {
                val query = intent.getStringExtra(SearchManager.QUERY)?.trim()
                if (!query.isNullOrEmpty()) {
                    viewModel.submitOmnibox(query)
                }
            }
            Intent.ACTION_PROCESS_TEXT -> {
                val selectedText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim()
                if (!selectedText.isNullOrEmpty()) {
                    viewModel.submitOmnibox(selectedText)
                }
            }
            Intent.ACTION_SEND -> {
                val sharedText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                if (!sharedText.isNullOrEmpty()) {
                    viewModel.submitOmnibox(sharedText)
                }
            }
            Intent.ACTION_VIEW -> {
                val uri = intent.data
                val scheme = uri?.scheme?.lowercase(Locale.ROOT)
                if (uri != null && scheme == "content") {
                    val mime = runCatching { contentResolver.getType(uri) }.getOrNull().orEmpty()
                    val displayName = resolveUriDisplayName(uri) ?: uri.lastPathSegment ?: "Document"
                    if (mime.equals("application/pdf", ignoreCase = true) ||
                        displayName.endsWith(".pdf", ignoreCase = true)
                    ) {
                        viewModel.openPdfInViewer(uri.toString(), displayName)
                    } else {
                        openLocalHtmlUri(uri)
                    }
                } else if (uri != null && (scheme == "http" || scheme == "https")) {
                    val incomingUrl = intent.dataString
                    if (!incomingUrl.isNullOrBlank()) {
                        viewModel.navigateActiveTab(incomingUrl)
                    }
                }
            }
        }
    }

    private fun openLocalHtmlUri(uri: Uri) {
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val resolvedMimeType = runCatching { contentResolver.getType(uri) }.getOrNull()
                val isSafeHtmlUri = com.fevro.browser.engine.BrowserEngineGuards.isAllowedLocalHtmlIntentUri(
                    scheme = uri.scheme,
                    authority = uri.authority,
                    appPackageName = packageName,
                    mimeType = resolvedMimeType
                )
                if (!isSafeHtmlUri) {
                    return@withContext Triple(false, "", "")
                }
                val maxBytes = 2 * 1024 * 1024 // 2 MB cap to guard memory
                val html = runCatching {
                    contentResolver.openInputStream(uri)?.use { input ->
                        val out = ByteArrayOutputStream()
                        val buffer = ByteArray(8192)
                        var total = 0
                        while (total < maxBytes) {
                            val read = input.read(buffer, 0, minOf(buffer.size, maxBytes - total))
                            if (read <= 0) break
                            out.write(buffer, 0, read)
                            total += read
                        }
                        out.toString(Charsets.UTF_8.name())
                    }
                }.getOrNull().orEmpty()
                val displayName = if (html.isNotBlank()) {
                    resolveUriDisplayName(uri) ?: uri.lastPathSegment ?: "Local Document"
                } else {
                    ""
                }
                Triple(true, displayName, html)
            }

            val (allowed, displayName, html) = result
            when {
                !allowed -> viewModel.showMessage("Blocked unsupported or unsafe local file")
                html.isNotBlank() -> viewModel.openLocalHtmlContent(displayName, html)
                else -> viewModel.showMessage("Could not open local HTML file")
            }
        }
    }

    private fun resolveUriDisplayName(uri: Uri): String? {
        return runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
        }.getOrNull()
    }

    companion object {
        const val ACTION_SHORTCUT_NEW_TAB = "com.fevro.browser.action.SHORTCUT_NEW_TAB"
        const val ACTION_SHORTCUT_INCOGNITO = "com.fevro.browser.action.SHORTCUT_INCOGNITO"
        const val ACTION_SHORTCUT_READING_LIST = "com.fevro.browser.action.SHORTCUT_READING_LIST"
        const val ACTION_WIDGET_SEARCH = "com.fevro.browser.action.WIDGET_SEARCH"
        const val ACTION_WIDGET_VOICE_SEARCH = "com.fevro.browser.action.WIDGET_VOICE_SEARCH"
        const val ACTION_WIDGET_QR_SCANNER = "com.fevro.browser.action.WIDGET_QR_SCANNER"
        const val ACTION_WIDGET_BOOKMARKS = "com.fevro.browser.action.WIDGET_BOOKMARKS"
        const val ACTION_OPEN_DOWNLOADS = "com.fevro.browser.action.OPEN_DOWNLOADS"

        private const val ACTION_PIP_REWIND_10 = "com.fevro.browser.pip.REWIND_10"
        private const val ACTION_PIP_PLAY_PAUSE = "com.fevro.browser.pip.PLAY_PAUSE"
        private const val ACTION_PIP_FORWARD_10 = "com.fevro.browser.pip.FORWARD_10"

        private const val PIP_REQ_REWIND = 5101
        private const val PIP_REQ_PLAY_PAUSE = 5102
        private const val PIP_REQ_FORWARD = 5103
    }
}
