package com.example.ui.screens

import android.os.Build
import android.webkit.WebView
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
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.BrowserPreferencesState
import com.example.data.MixedContentPolicy
import com.example.ui.theme.MonoCodeStyle
import com.example.ui.theme.ShieldEmerald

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

    item { SettingsSectionTitle("Site Permissions & Developer Tools") }
    item {
        SettingSwitchRow(
            title = "Remote WebView Debugging (USB)",
            subtitle = "Expose active tabs to Chrome DevTools (chrome://inspect) over ADB",
            checked = preferences.webViewDebuggingEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(webViewDebuggingEnabled = v) } },
            tag = "adv_webview_debugging"
        )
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

    item { SettingsSectionTitle("Engine Diagnostics") }
    item {
        EngineDiagnosticsCard(
            diagnostics = diagnostics,
            webViewDebugEnabled = preferences.webViewDebuggingEnabled,
            activeDnsLabel = preferences.secureDnsProvider.label
        )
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
}

@Composable
private fun EngineDiagnosticsCard(
    diagnostics: EngineDiagnosticsInfo,
    webViewDebugEnabled: Boolean,
    activeDnsLabel: String
) {
    val webViewPackage = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            runCatching { WebView.getCurrentWebViewPackage() }.getOrNull()
        } else null
    }
    val providerName = webViewPackage?.packageName ?: "Android System WebView"
    val providerVersion = webViewPackage?.versionName ?: "System Managed"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (webViewDebugEnabled) Icons.Rounded.BugReport else Icons.Rounded.Memory,
                    contentDescription = null,
                    tint = ShieldEmerald,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Chromium WebView Runtime",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
            DiagnosticMetricRow("Engine Package", providerName)
            DiagnosticMetricRow("Engine Version", providerVersion)
            DiagnosticMetricRow("Secure DNS", activeDnsLabel)
            DiagnosticMetricRow("Android API", "API ${Build.VERSION.SDK_INT} (${Build.VERSION.RELEASE})")
            DiagnosticMetricRow("Open Tabs", diagnostics.openTabsCount.toString())
            DiagnosticMetricRow("Active Shield Rules", diagnostics.activeFilterRules.toString())
            DiagnosticMetricRow("Lifetime Blocked", diagnostics.lifetimeTrackersBlocked.toString())
            DiagnosticMetricRow("Downloads Stored", diagnostics.downloadsCount.toString())
            DiagnosticMetricRow("Offline Reading List", diagnostics.readingListCount.toString())
            DiagnosticMetricRow("Encrypted Logins", diagnostics.savedPasswordsCount.toString())
        }
    }
}

@Composable
private fun DiagnosticMetricRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MonoCodeStyle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
