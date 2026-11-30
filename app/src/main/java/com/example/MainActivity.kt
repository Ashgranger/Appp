package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.BrowserRootScreen
import com.example.ui.theme.SwiftWebTheme
import com.example.viewmodel.ActiveOverlay
import com.example.viewmodel.BrowserViewModel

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
    }
}

