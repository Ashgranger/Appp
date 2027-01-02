package com.fevro.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GppMaybe
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.FilterRuleEntity
import com.fevro.browser.data.FilterSubscriptionEntity
import com.fevro.browser.data.PrivacyLevel
import com.fevro.browser.data.ShieldAllowlistEntity
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdBlockerScreen(
    preferences: BrowserPreferencesState,
    activePageHost: String?,
    isCurrentSiteProtected: Boolean,
    currentPageBlockedCount: Int,
    activeRuleCount: Int,
    filterSubscriptions: List<FilterSubscriptionEntity>,
    userCustomRules: List<FilterRuleEntity>,
    allowlistedHosts: List<ShieldAllowlistEntity>,
    isUpdatingFilters: Boolean,
    onUpdatePreferences: ((BrowserPreferencesState) -> BrowserPreferencesState) -> Unit,
    onApplyPrivacyLevel: (PrivacyLevel) -> Unit,
    onToggleCurrentSiteProtection: () -> Unit,
    onOpenTrackerInspector: () -> Unit,
    onToggleFilterSubscription: (String, Boolean) -> Unit,
    onAddCustomFilterSubscription: (String, String) -> Unit,
    onDeleteCustomFilterSubscription: (String) -> Unit,
    onUpdateFilterListsNow: () -> Unit,
    onAddCustomBlockedDomain: (String) -> Unit,
    onRemoveCustomBlockedDomain: (String) -> Unit,
    onAddAllowlistedHost: (String) -> Unit,
    onRemoveAllowlistedHost: (String) -> Unit,
    onClearAllAllowlistedHosts: () -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)

    val masterEnabled = preferences.shieldEnabledGlobally
    val numberFormat = remember { NumberFormat.getIntegerInstance() }
    var showAddFilterDialog by remember { mutableStateOf(false) }
    var newCustomDomain by remember { mutableStateOf("") }
    var newAllowlistHost by remember { mutableStateOf("") }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("ad_blocker_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Ad Blocker",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (masterEnabled) {
                                "${numberFormat.format(activeRuleCount)} active rules"
                            } else {
                                "Protection paused"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .testTag("ad_blocker_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 1. Hero status & stats card
                item(key = "hero_status") {
                    AdBlockerHeroCard(
                        enabled = masterEnabled,
                        totalBlocked = preferences.totalTrackersBlocked,
                        pageBlocked = currentPageBlockedCount,
                        activeRuleCount = activeRuleCount,
                        numberFormat = numberFormat,
                        onToggleMaster = { enabled ->
                            onUpdatePreferences { it.copy(shieldEnabledGlobally = enabled) }
                        }
                    )
                }

                // 2. Protection mode selector
                item(key = "protection_mode") {
                    ProtectionModeCard(
                        selectedLevel = preferences.privacyLevel,
                        enabled = masterEnabled,
                        onSelectLevel = onApplyPrivacyLevel
                    )
                }

                // 3. Current site quick control
                if (!activePageHost.isNullOrBlank()) {
                    item(key = "current_site") {
                        CurrentSiteProtectionCard(
                            host = activePageHost,
                            isProtected = masterEnabled && isCurrentSiteProtected,
                            masterEnabled = masterEnabled,
                            pageBlockedCount = currentPageBlockedCount,
                            onToggleProtection = onToggleCurrentSiteProtection,
                            onOpenTrackerInspector = onOpenTrackerInspector
                        )
                    }
                }

                // 4. Blocking controls
                item(key = "blocking_controls") {
                    AdBlockerSectionCard(title = "Blocking Rules") {
                        val contentAlpha = if (masterEnabled) 1f else 0.55f
                        Column(modifier = Modifier.alpha(contentAlpha)) {
                            AdBlockerToggleRow(
                                title = "Block Ads",
                                subtitle = "Filter ad networks, banners, and video pre-roll domains",
                                checked = preferences.blockAds,
                                enabled = masterEnabled,
                                tag = "ad_blocker_toggle_ads",
                                onCheckedChange = { checked ->
                                    onUpdatePreferences { it.copy(blockAds = checked) }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AdBlockerToggleRow(
                                title = "Block Trackers",
                                subtitle = "Stop analytics beacons, pixels, and cross-site scripts",
                                checked = preferences.blockTrackers,
                                enabled = masterEnabled,
                                tag = "ad_blocker_toggle_trackers",
                                onCheckedChange = { checked ->
                                    onUpdatePreferences { it.copy(blockTrackers = checked) }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AdBlockerToggleRow(
                                title = "Cosmetic Ad Hiding",
                                subtitle = "Collapse empty ad slots, sponsored cards, and overlays",
                                checked = preferences.cosmeticBlockingEnabled,
                                enabled = masterEnabled,
                                tag = "ad_blocker_toggle_cosmetic",
                                onCheckedChange = { checked ->
                                    onUpdatePreferences { it.copy(cosmeticBlockingEnabled = checked) }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AdBlockerToggleRow(
                                title = "Block Popups & Ad Redirects",
                                subtitle = "Prevent popunder tabs and unwanted ad hijacks",
                                checked = preferences.blockPopupsAndRedirects,
                                enabled = masterEnabled,
                                tag = "ad_blocker_toggle_popups",
                                onCheckedChange = { checked ->
                                    onUpdatePreferences { it.copy(blockPopupsAndRedirects = checked) }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AdBlockerToggleRow(
                                title = "Block Cookie Banners",
                                subtitle = "Hide intrusive GDPR consent overlays automatically",
                                checked = preferences.blockAnnoyances,
                                enabled = masterEnabled,
                                tag = "ad_blocker_toggle_annoyances",
                                onCheckedChange = { checked ->
                                    onUpdatePreferences { it.copy(blockAnnoyances = checked) }
                                }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            AdBlockerToggleRow(
                                title = "Strip URL Tracking Params",
                                subtitle = "Clean utm_*, fbclid, and gclid parameters from links",
                                checked = preferences.stripTrackingParamsEnabled,
                                enabled = masterEnabled,
                                tag = "ad_blocker_toggle_strip_params",
                                onCheckedChange = { checked ->
                                    onUpdatePreferences { it.copy(stripTrackingParamsEnabled = checked) }
                                }
                            )
                        }
                    }
                }

                // 5. Filter lists management
                item(key = "filter_lists") {
                    AdBlockerSectionCard(
                        title = "Filter Lists",
                        trailing = {
                            TextButton(
                                onClick = onUpdateFilterListsNow,
                                enabled = !isUpdatingFilters,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ad_blocker_update_lists_button")
                            ) {
                                if (isUpdatingFilters) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (isUpdatingFilters) "Updating" else "Update")
                            }
                        }
                    ) {
                        AdBlockerToggleRow(
                            title = "Update on Wi-Fi Only",
                            subtitle = "Save mobile data during background rule refreshes",
                            checked = preferences.filterUpdateWifiOnly,
                            enabled = true,
                            tag = "ad_blocker_toggle_wifi_only",
                            onCheckedChange = { checked ->
                                onUpdatePreferences { it.copy(filterUpdateWifiOnly = checked) }
                            }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        if (filterSubscriptions.isEmpty()) {
                            Text(
                                text = "Using built-in ad and tracker rules.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 10.dp)
                            )
                        } else {
                            filterSubscriptions.forEachIndexed { index, sub ->
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                FilterSubscriptionRow(
                                    subscription = sub,
                                    numberFormat = numberFormat,
                                    onToggle = { enabled -> onToggleFilterSubscription(sub.id, enabled) },
                                    onDelete = if (!sub.isBuiltIn) {
                                        { onDeleteCustomFilterSubscription(sub.id) }
                                    } else null
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { showAddFilterDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .testTag("ad_blocker_add_filter_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Add Custom Filter List")
                        }
                    }
                }

                // 6. Custom blocked domains
                item(key = "custom_blocked") {
                    AdBlockerSectionCard(title = "Custom Blocked Domains") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newCustomDomain,
                                onValueChange = { newCustomDomain = it },
                                placeholder = { Text("e.g. ads.example.com") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val cleaned = newCustomDomain.trim()
                                        if (cleaned.isNotEmpty()) {
                                            onAddCustomBlockedDomain(cleaned)
                                            newCustomDomain = ""
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ad_blocker_custom_domain_input")
                            )
                            Button(
                                onClick = {
                                    val cleaned = newCustomDomain.trim()
                                    if (cleaned.isNotEmpty()) {
                                        onAddCustomBlockedDomain(cleaned)
                                        newCustomDomain = ""
                                    }
                                },
                                enabled = newCustomDomain.isNotBlank(),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ad_blocker_add_custom_domain_button")
                            ) {
                                Text("Block")
                            }
                        }

                        if (userCustomRules.isEmpty()) {
                            Text(
                                text = "No custom blocked domains yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        } else {
                            Spacer(Modifier.height(10.dp))
                            userCustomRules.forEachIndexed { index, rule ->
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                DomainItemRow(
                                    domain = rule.domain,
                                    isBlocked = true,
                                    onRemove = { onRemoveCustomBlockedDomain(rule.domain) },
                                    removeTag = "ad_blocker_remove_custom_${rule.domain}"
                                )
                            }
                        }
                    }
                }

                // 7. Trusted sites / allowlist
                item(key = "trusted_sites") {
                    AdBlockerSectionCard(
                        title = "Trusted Sites",
                        trailing = if (allowlistedHosts.isNotEmpty()) {
                            {
                                TextButton(
                                    onClick = onClearAllAllowlistedHosts,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("ad_blocker_clear_allowlist_button")
                                ) {
                                    Text("Clear All")
                                }
                            }
                        } else null
                    ) {
                        Text(
                            text = "Sites listed here are excluded from ad and tracker blocking.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newAllowlistHost,
                                onValueChange = { newAllowlistHost = it },
                                placeholder = { Text("e.g. example.com") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                keyboardActions = KeyboardActions(
                                    onDone = {
                                        val cleaned = newAllowlistHost.trim()
                                        if (cleaned.isNotEmpty()) {
                                            onAddAllowlistedHost(cleaned)
                                            newAllowlistHost = ""
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("ad_blocker_allowlist_input")
                            )
                            OutlinedButton(
                                onClick = {
                                    val cleaned = newAllowlistHost.trim()
                                    if (cleaned.isNotEmpty()) {
                                        onAddAllowlistedHost(cleaned)
                                        newAllowlistHost = ""
                                    }
                                },
                                enabled = newAllowlistHost.isNotBlank(),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("ad_blocker_add_allowlist_button")
                            ) {
                                Text("Trust")
                            }
                        }

                        if (allowlistedHosts.isEmpty()) {
                            Text(
                                text = "All websites are currently protected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 10.dp)
                            )
                        } else {
                            Spacer(Modifier.height(10.dp))
                            allowlistedHosts.forEachIndexed { index, entry ->
                                if (index > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                DomainItemRow(
                                    domain = entry.host,
                                    isBlocked = false,
                                    onRemove = { onRemoveAllowlistedHost(entry.host) },
                                    removeTag = "ad_blocker_remove_allowlist_${entry.host}"
                                )
                            }
                        }
                    }
                }

                item(key = "bottom_spacer") {
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
    }

    if (showAddFilterDialog) {
        AddCustomFilterListDialog(
            onDismiss = { showAddFilterDialog = false },
            onAdd = { name, url ->
                onAddCustomFilterSubscription(name, url)
                showAddFilterDialog = false
            }
        )
    }
}

@Composable
private fun AdBlockerHeroCard(
    enabled: Boolean,
    totalBlocked: Long,
    pageBlocked: Int,
    activeRuleCount: Int,
    numberFormat: NumberFormat,
    onToggleMaster: (Boolean) -> Unit
) {
    val containerColor = if (enabled) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    }
    val borderColor = if (enabled) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(54.dp)
                        .clip(CircleShape)
                        .background(
                            if (enabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                ) {
                    Icon(
                        imageVector = if (enabled) Icons.Filled.Shield else Icons.Outlined.Shield,
                        contentDescription = null,
                        tint = if (enabled) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(28.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (enabled) "Protection Active" else "Ad Blocker Paused",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (enabled) {
                            "Blocking ads, popups & tracking across tabs"
                        } else {
                            "Tap the switch to resume blocking"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggleMaster,
                    modifier = Modifier.testTag("ad_blocker_master_switch")
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AdBlockerStatTile(
                    label = "Total Blocked",
                    value = numberFormat.format(totalBlocked),
                    modifier = Modifier.weight(1f)
                )
                AdBlockerStatTile(
                    label = "This Page",
                    value = numberFormat.format(pageBlocked),
                    modifier = Modifier.weight(1f)
                )
                AdBlockerStatTile(
                    label = "Active Rules",
                    value = numberFormat.format(activeRuleCount),
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun AdBlockerStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ProtectionModeCard(
    selectedLevel: PrivacyLevel,
    enabled: Boolean,
    onSelectLevel: (PrivacyLevel) -> Unit
) {
    AdBlockerSectionCard(title = "Protection Mode") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PrivacyLevel.entries.forEach { level ->
                val isSelected = level == selectedLevel
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = when {
                        isSelected && enabled -> MaterialTheme.colorScheme.primary
                        isSelected -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    },
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSelectLevel(level) }
                        .testTag("ad_blocker_mode_${level.name.lowercase()}")
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = level.label,
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = when {
                                isSelected && enabled -> MaterialTheme.colorScheme.onPrimary
                                isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 1
                        )
                        Text(
                            text = level.tagline,
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                isSelected && enabled -> MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                isSelected -> MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = selectedLevel.summary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CurrentSiteProtectionCard(
    host: String,
    isProtected: Boolean,
    masterEnabled: Boolean,
    pageBlockedCount: Int,
    onToggleProtection: () -> Unit,
    onOpenTrackerInspector: () -> Unit
) {
    AdBlockerSectionCard(title = "Current Site") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (isProtected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = if (isProtected) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = host,
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when {
                        !masterEnabled -> "Global ad blocker is paused"
                        isProtected -> "Shield on • $pageBlockedCount blocked on this page"
                        else -> "Trusted site • shielding paused here"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onToggleProtection,
                enabled = masterEnabled,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("ad_blocker_current_site_toggle")
            ) {
                Icon(
                    imageVector = if (isProtected) Icons.Filled.GppMaybe else Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(if (isProtected) "Trust Site" else "Protect Site")
            }
            Button(
                onClick = onOpenTrackerInspector,
                modifier = Modifier
                    .weight(1f)
                    .minimumInteractiveComponentSize()
                    .testTag("ad_blocker_inspect_trackers_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text("Inspect")
            }
        }
    }
}

@Composable
private fun AdBlockerSectionCard(
    title: String,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )
                trailing?.invoke()
            }
            content()
        }
    }
}

@Composable
private fun AdBlockerToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun FilterSubscriptionRow(
    subscription: FilterSubscriptionEntity,
    numberFormat: NumberFormat,
    onToggle: (Boolean) -> Unit,
    onDelete: (() -> Unit)?
) {
    val updatedLabel = remember(subscription.lastUpdatedAt) {
        if (subscription.lastUpdatedAt <= 0L) {
            "Built-in"
        } else {
            "Updated ${SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(subscription.lastUpdatedAt))}"
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = subscription.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Text(
                        text = subscription.category.lowercase().replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            Text(
                text = "${numberFormat.format(subscription.ruleCount)} rules • $updatedLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (onDelete != null) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("ad_blocker_delete_list_${subscription.id}")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteOutline,
                    contentDescription = "Delete ${subscription.name}",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
        Switch(
            checked = subscription.isEnabled,
            onCheckedChange = onToggle,
            modifier = Modifier.testTag("ad_blocker_list_switch_${subscription.id}")
        )
    }
}

@Composable
private fun DomainItemRow(
    domain: String,
    isBlocked: Boolean,
    onRemove: () -> Unit,
    removeTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (isBlocked) Icons.Filled.Block else Icons.Filled.CheckCircle,
            contentDescription = null,
            tint = if (isBlocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = domain,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        IconButton(
            onClick = onRemove,
            modifier = Modifier.testTag(removeTag)
        ) {
            Icon(
                imageVector = Icons.Rounded.Close,
                contentDescription = "Remove $domain",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun AddCustomFilterListDialog(
    onDismiss: () -> Unit,
    onAdd: (name: String, url: String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    val validUrl = url.trim().startsWith("https://", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Filter List") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Subscribe to an Adblock or hosts-format filter list served over HTTPS.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("List name") },
                    placeholder = { Text("e.g. Regional Ads") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ad_blocker_dialog_list_name")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("HTTPS URL") },
                    placeholder = { Text("https://example.com/filters.txt") },
                    singleLine = true,
                    isError = url.isNotBlank() && !validUrl,
                    supportingText = if (url.isNotBlank() && !validUrl) {
                        { Text("URL must start with https://") }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ad_blocker_dialog_list_url")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(name.trim().ifBlank { "Custom Filter List" }, url.trim()) },
                enabled = validUrl,
                modifier = Modifier.testTag("ad_blocker_dialog_confirm")
            ) {
                Text("Add List")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
