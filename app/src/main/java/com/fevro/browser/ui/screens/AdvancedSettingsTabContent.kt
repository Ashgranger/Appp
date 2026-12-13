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
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material3.HorizontalDivider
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
    onOpenUserScripts: () -> Unit = {},
    activeUserScriptsCount: Int = 0,
    onOpenCrashReports: () -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    onExportSettingsBackup: () -> Unit = {},
    onImportSettingsBackup: () -> Unit = {},
    onRequestResetSitePermissions: () -> Unit,
    onRequestResetAllSettings: () -> Unit
) {
    item { SettingsSectionTitle("Web Platform & Scripting") }
    item {
        SettingSwitchRow(
            title = "Enable JavaScript",
            checked = preferences.javaScriptEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(javaScriptEnabled = v) } },
            tag = "adv_javascript_enabled"
        )
    }
    item {
        SettingSwitchRow(
            title = "DOM Storage (LocalStorage & IndexedDB)",
            checked = preferences.domStorageEnabled,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(domStorageEnabled = v) } },
            tag = "adv_dom_storage"
        )
    }
    item {
        SettingSwitchRow(
            title = "Allow Geolocation Requests Globally",
            checked = preferences.allowGeolocationGlobally,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(allowGeolocationGlobally = v) } },
            tag = "adv_allow_geolocation"
        )
    }
    item {
        SettingSwitchRow(
            title = "Pinch-to-Zoom Web Pages",
            checked = preferences.supportPinchZoom,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(supportPinchZoom = v) } },
            tag = "adv_support_pinch_zoom"
        )
    }
    item {
        SettingSwitchRow(
            title = "Force Enable Zoom on All Sites",
            checked = preferences.forceEnableZoom,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(forceEnableZoom = v) } },
            tag = "adv_force_enable_zoom"
        )
    }
    item {
        SettingSwitchRow(
            title = "Hardware GPU Acceleration",
            checked = preferences.hardwareAcceleration,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(hardwareAcceleration = v) } },
            tag = "adv_hardware_acceleration"
        )
    }
    item {
        SettingSwitchRow(
            title = "Open Links in External Apps",
            checked = preferences.openLinksInExternalApps,
            onCheckedChange = { v -> onUpdatePreferences { it.copy(openLinksInExternalApps = v) } },
            tag = "adv_open_external_apps"
        )
    }
    item {
        SettingSwitchRow(
            title = "Background Media Playback",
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
                    selected = preferences.mixedContentPolicy == policy,
                    onClick = { onUpdatePreferences { it.copy(mixedContentPolicy = policy) } },
                    tag = "adv_mixed_content_${policy.name.lowercase()}"
                )
            }
        }
    }

    item { SettingsSectionTitle("Diagnostics, Permissions & Developer Tools") }
    item {
        Surface(
            onClick = onOpenUserScripts,
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("adv_userscripts_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Code,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text("Userscripts & Custom CSS", style = MaterialTheme.typography.titleSmall)
                    if (activeUserScriptsCount > 0) {
                        Text(
                            text = "$activeUserScriptsCount active",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    if (diagnostics.pendingCrashReportsCount > 0 || diagnostics.crashReportsCount > 0) {
                        Text(
                            text = if (diagnostics.pendingCrashReportsCount > 0) {
                                "${diagnostics.pendingCrashReportsCount} unsent"
                            } else {
                                "${diagnostics.crashReportsCount} saved"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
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
                        text = "${diagnostics.sitePermissionOverridesCount} sites",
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

    item { SettingsSectionTitle("Settings Backup & Restore") }
    item {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("adv_settings_backup_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Preferences Backup (JSON)",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportSettingsBackup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("adv_export_settings_button")
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export JSON")
                    }
                    OutlinedButton(
                        onClick = onImportSettingsBackup,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("adv_import_settings_button")
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Import JSON")
                    }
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
                Text(
                    text = "Replay Quick Setup Guide",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f)
                )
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
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = com.fevro.browser.ui.components.PrivacyPolicyConfig.APP_NAME_EN,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "Developer: ${com.fevro.browser.ui.components.PrivacyPolicyConfig.DEVELOPER_NAME}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("adv_about_developer_text")
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        val editionTag = when {
                            com.fevro.browser.data.RegionDetector.isChinaMainland -> " CN"
                            com.fevro.browser.BuildConfig.APPGALLERY_EDITION -> " AG"
                            else -> ""
                        }
                        Text(
                            text = "v${com.fevro.browser.BuildConfig.VERSION_NAME} (${com.fevro.browser.BuildConfig.VERSION_CODE})$editionTag",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("adv_about_version_badge")
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                Surface(
                    onClick = onOpenPrivacyPolicy,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("adv_about_privacy_policy_row")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PrivacyTip,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Privacy Policy / 隐私政策",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = com.fevro.browser.ui.components.PrivacyPolicyConfig.PRIVACY_POLICY_URL,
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
        }
    }
}
