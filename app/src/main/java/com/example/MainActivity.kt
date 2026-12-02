package com.example

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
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
import com.example.localization.AppLanguage
import com.example.localization.LocalAppStrings
import com.example.localization.appStringsFor
import com.example.ui.BrowserRootScreen
import com.example.ui.theme.SwiftWebTheme
import com.example.viewmodel.ActiveOverlay
import com.example.viewmodel.BrowserViewModel
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val hasPrivateTabOpen = state.incognitoTabs.isNotEmpty()
            val isIncognito = state.activeTab?.isIncognito == true ||
                (state.activeOverlay == ActiveOverlay.TAB_SWITCHER && state.tabSwitcherIncognitoSegment)
            val configuration = LocalConfiguration.current
            val selectedLanguage = remember(state.preferences.appLanguageTag) {
                AppLanguage.fromTag(state.preferences.appLanguageTag)
            }
            val effectiveLanguage = remember(selectedLanguage, configuration) {
                val deviceLocale = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.N) {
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

            LaunchedEffect(hasPrivateTabOpen) {
                if (hasPrivateTabOpen) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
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
        handleIncomingIntent(intent)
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
            Intent.ACTION_VIEW -> {
                val incomingUrl = intent.dataString
                if (!incomingUrl.isNullOrBlank()) {
                    viewModel.navigateActiveTab(incomingUrl)
                }
            }
        }
    }

    companion object {
        const val ACTION_SHORTCUT_NEW_TAB = "com.example.action.SHORTCUT_NEW_TAB"
        const val ACTION_SHORTCUT_INCOGNITO = "com.example.action.SHORTCUT_INCOGNITO"
        const val ACTION_SHORTCUT_READING_LIST = "com.example.action.SHORTCUT_READING_LIST"
        const val ACTION_OPEN_DOWNLOADS = "com.example.action.OPEN_DOWNLOADS"
    }
}

