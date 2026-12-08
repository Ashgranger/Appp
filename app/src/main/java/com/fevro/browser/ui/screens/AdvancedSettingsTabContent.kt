package com.fevro.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.MixedContentPolicy

data class EngineDiagnosticsInfo(
    val openTabsCount: Int,
    val activeFilterRules: Int,
    val sitePermissionOverridesCount: Int,
    val downloadsCount: Int,
    val readingListCount: Int,
    val savedPasswordsCount: Int,
    val lifetimeTrackersBlocked: Long,
    val crashReportsCount: Int = 0,
    val pendingCrashReportsCount: Int = 0
)

internal fun LazyListScope.advancedSettingsSection(
    preferences: BrowserPreferencesState,
    diagnostics: EngineDiagnosticsInfo,
    onUpdatePreferences: ((BrowserPreferencesState) -> BrowserPreferencesState) -> Unit,
    onOpenCrashReports: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    onRequestResetSitePermissions: () -> Unit,
    onRequestResetAllSettings: () -> Unit
) {
    item { SettingsSectionTitle("Web Platform & Scripting") }
    item {
        SettingSwitchRow(
            title = "Enable JavaScript",
            subtitle = "Turn off for strict static reading and maximum hardening (some modern web apps require JS)",
            checked = preferences.javaScriptEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(javaScriptEnabled = v) } },
            tag = "adv_javascript_enabled"
        )
    }
    item {
        SettingSwitchRow(
            title = "DOM Storage (LocalStorage & IndexedDB)",
            subtitle = "Allow websites to store local app state in normal tabs (always disabled in Incognito)",
            checked = preferences.domStorageEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(domStorageEnabled = v) } },
            tag = "adv_dom_storage"
        )
    }
    item {
        SettingSwitchRow(
            title = "Allow Geolocation Requests Globally",
            subtitle = "When off, all site location requests are automatically denied without prompting",
            checked = preferences.allowGeolocationGlobally,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(allowGeolocationGlobally = v) } },
            tag = "adv_allow_geolocation"
        )
    }
    item {
        SettingSwitchRow(
            title = "Pinch-to-Zoom Web Pages",
            subtitle = "Enable smooth multi-touch zoom gestures across websites",
            checked = preferences.supportPinchZoom,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(supportPinchZoom = v) } },
            tag = "adv_support_pinch_zoom"
        )
    }
    item {
        SettingSwitchRow(
            title = "Force Enable Zoom on All Sites",
            subtitle = "Override restrictive mobile viewport tags (user-scalable=no) for accessibility",
            checked = preferences.forceEnableZoom,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(forceEnableZoom = v) } },
            tag = "adv_force_enable_zoom"
        )
    }
    item {
        SettingSwitchRow(
            title = "Hardware GPU Acceleration",
            subtitle = "Use GPU compositing for smooth scrolling and video playback",
            checked = preferences.hardwareAcceleration,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(hardwareAcceleration = v) } },
            tag = "adv_hardware_acceleration"
        )
    }
    item {
        SettingSwitchRow(
            title = "Open Links in External Apps",
            subtitle = "Allow mailto:, tel:, maps, and verified app deep links to launch installed apps",
            checked = preferences.openLinksInExternalApps,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(openLinksInExternalApps = v) } },
            tag = "adv_open_external_apps"
        )
    }
    item {
        SettingSwitchRow(
            title = "Background Media Playback",
            subtitle = "Keep audio and videos playing when you minimize Fevro or lock the screen",
            checked = preferences.backgroundAudioEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(backgroundAudioEnabled = v) } },
            tag = "adv_background_audio"
        )
    }

    item { SettingsSectionTitle("Transport & Mixed Content Security") }
    item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MixedContentPolicy.entries.forEach { policy ->
                SelectableOptionCard(
                    title = policy.label,
                    subtitle = policy.subtitle,
                    selected = preferences.mixedContentPolicy == policy,
                    onClick = { onUpdatePreferences { it.copy(mixedContentPolicy = policy) } },
                    tag = "adv_mixed_content_${policy.name.lowercase()}"
                )
            }
        }
    }

    item { SettingsSectionTitle("Telemetry, Permissions & Developer Tools") }
    item {
        SettingSwitchRow(
            title = "Anonymous Usage Telemetry",
            subtitle = "Share privacy-safe feature counts (never URLs, search queries, or Incognito activity). Off automatically in Paranoid mode.",
            checked = preferences.analyticsEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(analyticsEnabled = v) } },
            tag = "adv_analytics_enabled"
        )
    }
    item {
        Surface(
            onClick = onOpenCrashReports,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("adv_crash_reports_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.BugReport,
                    contentDescription = null,
                    tint = if (diagnostics.pendingCrashReportsCount > 0) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Crash Reports & Diagnostics", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = when {
                            diagnostics.pendingCrashReportsCount > 0 ->
                                "${diagnostics.pendingCrashReportsCount} unsent report(s) • Review, share, or send"
                            diagnostics.crashReportsCount > 0 ->
                                "${diagnostics.crashReportsCount} saved report(s) • Tap to view logs or capture snapshot"
                            preferences.crashReportingEnabled ->
                                "No crashes recorded • Tap to manage settings or capture snapshot"
                            else ->
                                "Crash capture paused • Tap to enable or review reports"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (diagnostics.crashReportsCount > 0) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (diagnostics.pendingCrashReportsCount > 0) {
                            MaterialTheme.colorScheme.errorContainer
                        } else {
                            MaterialTheme.colorScheme.secondaryContainer
                        }
                    ) {
                        Text(
                            text = "${diagnostics.crashReportsCount}",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = if (diagnostics.pendingCrashReportsCount > 0) {
                                MaterialTheme.colorScheme.onErrorContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    if (com.fevro.browser.BuildConfig.DEBUG) {
        item {
            SettingSwitchRow(
                title = "Remote WebView Debugging (USB)",
                subtitle = "Expose active tabs to Chrome DevTools (chrome://inspect) over ADB (Debug builds only)",
                checked = preferences.webViewDebuggingEnabled,
                onCheckedChange = { v -> onUpdatePreferences { it.copy(webViewDebuggingEnabled = v) } },
                tag = "adv_webview_debugging"
            )
        }
    }
    item {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Per-Site Permission Overrides", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = if (diagnostics.sitePermissionOverridesCount > 0) {
                            "${diagnostics.sitePermissionOverridesCount} site(s) have custom Camera, Mic, JS, Cookie, or Location rules"
                        } else {
                            "All sites currently use global default permissions"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = onRequestResetSitePermissions,
                    enabled = diagnostics.sitePermissionOverridesCount > 0,
                    modifier = Modifier.testTag("adv_reset_site_permissions")
                ) {
                    Text("Reset")
                }
            }
        }
    }

    item { SettingsSectionTitle("Setup & Reset") }
    item {
        Surface(
            onClick = onReplayOnboarding,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("adv_replay_onboarding_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Replay Quick Setup Guide", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Revisit default browser, search engine, and one-handed bar layout",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ChevronRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    item {
        OutlinedButton(
            onClick = onRequestResetAllSettings,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("adv_reset_all_settings_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.RestartAlt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text("Reset All Browser Settings to Defaults", color = MaterialTheme.colorScheme.error)
        }
    }

    item { SettingsSectionTitle("About") }
    item {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("adv_about_fevro_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Fevro Browser",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            text = "v${com.fevro.browser.BuildConfig.VERSION_NAME} (${com.fevro.browser.BuildConfig.VERSION_CODE})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("adv_about_version_badge")
                        )
                    }
                }
                Text(
                    text = "Version ${com.fevro.browser.BuildConfig.VERSION_NAME} • Build ${com.fevro.browser.BuildConfig.VERSION_CODE}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Privacy-first Android web browser with Fevro Shield ad blocking, Site Tracker Inspector, Reading Mode, and local encrypted password storage.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "Data Safety: Browsing history, bookmarks, downloads, and tracker reports stay stored locally on your device. Saved passwords are encrypted with Android Keystore. Incognito tabs leave zero local or analytics trace, and advertising ID collection is disabled.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
