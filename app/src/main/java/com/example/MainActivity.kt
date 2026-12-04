package com.example

import android.app.PictureInPictureParams
import android.app.SearchManager
import android.app.UiModeManager
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ThemeMode
import com.example.localization.AppLanguage
import com.example.localization.LocalAppStrings
import com.example.localization.appStringsFor
import com.example.ui.BrowserRootScreen
import com.example.ui.theme.SwiftWebTheme
import com.example.viewmodel.ActiveOverlay
import com.example.viewmodel.BrowserViewModel
import java.io.ByteArrayOutputStream
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val isIncognito = state.activeTab?.isIncognito == true ||
                (state.activeOverlay == ActiveOverlay.TAB_SWITCHER && state.tabSwitcherIncognitoSegment)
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
                    BrowserRootScreen(viewModel = viewModel)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.onAppForegrounded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        viewModel.onSystemUiModeChanged()
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            viewModel.shouldEnterPictureInPicture() &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        viewModel.persistOpenTabsNow()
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
                if (uri != null && (scheme == "content" || scheme == "file")) {
                    openLocalHtmlUri(uri)
                } else {
                    val incomingUrl = intent.dataString
                    if (!incomingUrl.isNullOrBlank()) {
                        viewModel.navigateActiveTab(incomingUrl)
                    }
                }
            }
        }
    }

    private fun openLocalHtmlUri(uri: Uri) {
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
        }.getOrNull()

        if (!html.isNullOrBlank()) {
            val displayName = resolveUriDisplayName(uri) ?: uri.lastPathSegment ?: "Local Document"
            viewModel.openLocalHtmlContent(displayName, html)
        } else {
            viewModel.showMessage("Could not open local HTML file")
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
        const val ACTION_SHORTCUT_NEW_TAB = "com.example.action.SHORTCUT_NEW_TAB"
        const val ACTION_SHORTCUT_INCOGNITO = "com.example.action.SHORTCUT_INCOGNITO"
        const val ACTION_SHORTCUT_READING_LIST = "com.example.action.SHORTCUT_READING_LIST"
        const val ACTION_OPEN_DOWNLOADS = "com.example.action.OPEN_DOWNLOADS"
    }
}


