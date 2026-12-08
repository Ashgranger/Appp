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
    val lifetimeTrackersBlocked: Long
)

internal fun LazyListScope.advancedSettingsSection(
    preferences: BrowserPreferencesState,
    diagnostics: EngineDiagnosticsInfo,
    onUpdatePreferences: ((BrowserPreferencesState) -> BrowserPreferencesState) -> Unit,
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

    item { SettingsSectionTitle("Reset") }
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

    item { SettingsSectionTitle("About Fevro & Data Safety") }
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
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Fevro Browser • v${com.fevro.browser.BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.titleSmall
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
