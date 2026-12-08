package com.fevro.browser.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.data.SiteTrackerExceptionEntity
import com.fevro.browser.data.SiteTrackerStatsEntity
import com.fevro.browser.engine.SiteTrackerRecord
import com.fevro.browser.engine.SwiftShieldEngine
import com.fevro.browser.engine.TrackerCategory
import com.fevro.browser.engine.TrackerDirectory
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.ui.theme.WarningAmber
import com.fevro.browser.viewmodel.TabSession

internal data class TrackerDisplayItem(
    val trackerHost: String,
    val company: String,
    val category: TrackerCategory,
    val reason: String,
    val blockedHits: Int,
    val allowedHits: Int,
    val siteException: SiteTrackerExceptionEntity?
) {
    val totalHits: Int get() = blockedHits + allowedHits
    val isEffectiveBlocked: Boolean
        get() = when {
            siteException != null -> !siteException.allowTracker
            allowedHits > 0 && blockedHits == 0 -> false
            else -> true
        }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SiteTrackerInspectorScreen(
    tab: TabSession,
    isSiteProtected: Boolean,
    siteTrackerStats: List<SiteTrackerStatsEntity>,
    siteTrackerExceptions: List<SiteTrackerExceptionEntity>,
    onToggleSiteProtection: () -> Unit,
    onSetSiteTrackerException: (siteHost: String, trackerHost: String, allowTracker: Boolean) -> Unit,
    onRemoveSiteTrackerException: (siteHost: String, trackerHost: String) -> Unit,
    onReloadActiveTab: () -> Unit,
    onOpenSiteUrl: (String) -> Unit,
    onDeleteSiteStats: (String) -> Unit,
    onClearAllSiteStats: () -> Unit,
    onClearAllSiteExceptions: () -> Unit,
    onClose: () -> Unit
) {
    val normalizedSiteHost = remember(tab.url, tab.displayHost) {
        SwiftShieldEngine.normalizeHost(tab.url).ifBlank { tab.displayHost.lowercase() }
    }
    var selectedTab by remember(tab.id, tab.isStartPage) {
        mutableIntStateOf(if (tab.isStartPage) 1 else 0)
    }
    var selectedCategory by remember(tab.id, normalizedSiteHost) {
        mutableStateOf<TrackerCategory?>(null)
    }
    var searchQuery by remember(tab.id, normalizedSiteHost) { mutableStateOf("") }
    var rulesDirty by remember(tab.id, normalizedSiteHost) { mutableStateOf(false) }
    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showClearStatsConfirm by remember { mutableStateOf(false) }
    var showClearRulesConfirm by remember { mutableStateOf(false) }

    val exceptionsForCurrentSite = remember(siteTrackerExceptions, normalizedSiteHost) {
        siteTrackerExceptions
            .filter { it.siteHost.equals(normalizedSiteHost, ignoreCase = true) }
            .associateBy { it.trackerHost.lowercase() }
    }

    val combinedSiteItems = remember(tab.trackerRecords, exceptionsForCurrentSite) {
        val map = LinkedHashMap<String, TrackerDisplayItem>()
        tab.trackerRecords.values.forEach { record ->
            val key = record.trackerHost.lowercase()
            map[key] = TrackerDisplayItem(
                trackerHost = record.trackerHost,
                company = record.company,
                category = record.category,
                reason = record.reason,
                blockedHits = record.blockedHits,
                allowedHits = record.allowedHits,
                siteException = exceptionsForCurrentSite[key]
            )
        }
        exceptionsForCurrentSite.values.forEach { ex ->
            val key = ex.trackerHost.lowercase()
            if (!map.containsKey(key)) {
                val attr = TrackerDirectory.attribute(ex.trackerHost, TrackerCategory.CUSTOM)
                map[key] = TrackerDisplayItem(
                    trackerHost = ex.trackerHost,
                    company = attr.company,
                    category = attr.category,
                    reason = if (ex.allowTracker) "Allowed by per-site rule" else "Blocked by per-site rule",
                    blockedHits = 0,
                    allowedHits = 0,
                    siteException = ex
                )
            }
        }
        map.values.sortedWith(
            compareByDescending<TrackerDisplayItem> { it.totalHits }
                .thenBy { it.trackerHost }
        )
    }

    val filteredSiteItems = remember(combinedSiteItems, selectedCategory, searchQuery) {
        val q = searchQuery.trim().lowercase()
        combinedSiteItems.filter { item ->
            val matchesCat = selectedCategory == null || item.category == selectedCategory
            val matchesQuery = q.isEmpty() ||
                item.trackerHost.lowercase().contains(q) ||
                item.company.lowercase().contains(q) ||
                item.category.label.lowercase().contains(q)
            matchesCat && matchesQuery
        }
    }

    val categoryCounts = remember(combinedSiteItems) {
        combinedSiteItems
            .groupBy { it.category }
            .mapValues { (_, list) -> list.sumOf { it.totalHits.coerceAtLeast(1) } }
    }

    val privacyGrade = remember(
        tab.isSecure,
        isSiteProtected,
        tab.trackerRecords,
        tab.strippedParamsCount,
        tab.popupsBlockedCount
    ) {
        TrackerDirectory.computePrivacyGrade(
            isSecure = tab.isSecure,
            isSiteProtected = isSiteProtected,
            records = tab.trackerRecords.values,
            strippedParamsCount = tab.strippedParamsCount,
            popupsBlockedCount = tab.popupsBlockedCount
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("tracker_inspector_back")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Close Site Tracker Inspector"
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Site Tracker Inspector",
                                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (selectedTab == 0 && !tab.isStartPage) {
                                        normalizedSiteHost
                                    } else {
                                        "${siteTrackerStats.size} sites monitored • ${siteTrackerExceptions.size} site rules"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!tab.isStartPage && selectedTab == 0) {
                                IconButton(
                                    onClick = {
                                        rulesDirty = false
                                        onReloadActiveTab()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("tracker_inspector_reload_top")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = "Reload site",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Segmented Tab Switcher ("This Site" vs "All Sites")
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                InspectorSegmentTab(
                                    label = "This Site",
                                    badgeCount = if (tab.isStartPage) 0 else combinedSiteItems.size,
                                    selected = selectedTab == 0,
                                    onClick = { selectedTab = 0 },
                                    tag = "tracker_tab_this_site",
                                    modifier = Modifier.weight(1f)
                                )
                                InspectorSegmentTab(
                                    label = "All Sites",
                                    badgeCount = siteTrackerStats.size,
                                    selected = selectedTab == 1,
                                    onClick = { selectedTab = 1 },
                                    tag = "tracker_tab_all_sites",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (tab.isStartPage) {
                        item {
                            StartPageInspectorEmptyCard(
                                monitoredSitesCount = siteTrackerStats.size,
                                onSwitchToAllSites = { selectedTab = 1 }
                            )
                        }
                    } else {
                        item(key = "privacy_grade_hero") {
                            PrivacyGradeHeroCard(
                                siteHost = normalizedSiteHost,
                                tab = tab,
                                isSiteProtected = isSiteProtected,
                                privacyGrade = privacyGrade,
                                uniqueCompaniesCount = combinedSiteItems.map { it.company }.distinct().size,
                                onToggleSiteProtection = {
                                    onToggleSiteProtection()
                                    rulesDirty = true
                                }
                            )
                        }

                        if (rulesDirty) {
                            item(key = "reload_apply_banner") {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "Rules updated. Reload to apply changes.",
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                rulesDirty = false
                                                onReloadActiveTab()
                                            },
                                            modifier = Modifier.testTag("tracker_inspector_reload_apply")
                                        ) {
                                            Text("Reload")
                                        }
                                    }
                                }
                            }
                        }

                        if (categoryCounts.isNotEmpty()) {
                            item(key = "category_breakdown") {
                                TrackerCategoryBreakdownCard(
                                    categoryCounts = categoryCounts,
                                    selectedCategory = selectedCategory,
                                    onSelectCategory = { selectedCategory = it }
                                )
                            }
                        }

                        item(key = "trackers_header_and_actions") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Trackers & Site Rules (${filteredSiteItems.size})",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    FilledTonalButton(
                                        onClick = { showAddRuleDialog = true },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("tracker_inspector_add_rule_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Block Domain", style = MaterialTheme.typography.labelMedium)
                                    }
                                }

                                if (combinedSiteItems.size > 4 || searchQuery.isNotEmpty()) {
                                    OutlinedTextField(
                                        value = searchQuery,
                                        onValueChange = { searchQuery = it },
                                        placeholder = { Text("Filter trackers or companies") },
                                        singleLine = true,
                                        leadingIcon = {
                                            Icon(Icons.Filled.Search, contentDescription = null)
                                        },
                                        trailingIcon = if (searchQuery.isNotEmpty()) {
                                            {
                                                IconButton(onClick = { searchQuery = "" }) {
                                                    Icon(Icons.Filled.Close, contentDescription = "Clear search")
                                                }
                                            }
                                        } else null,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("tracker_inspector_search")
                                    )
                                }
                            }
                        }

                        if (filteredSiteItems.isEmpty()) {
                            item(key = "no_trackers_detected") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(20.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Shield,
                                            contentDescription = null,
                                            tint = ShieldEmerald,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = if (combinedSiteItems.isEmpty()) {
                                                "No trackers detected on $normalizedSiteHost"
                                            } else {
                                                "No trackers match your filter"
                                            },
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                        )
                                        Text(
                                            text = if (combinedSiteItems.isEmpty()) {
                                                "As this page makes network requests, any blocked or allowed trackers will appear here in real time."
                                            } else {
                                                "Clear the search or category chip to see all detected trackers."
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else {
                            items(
                                items = filteredSiteItems,
                                key = { "tracker_${it.trackerHost}" }
                            ) { item ->
                                SiteTrackerRowCard(
                                    item = item,
                                    isSiteShieldActive = isSiteProtected,
                                    onToggleBlock = { shouldBlock ->
                                        if (!shouldBlock) {
                                            onSetSiteTrackerException(normalizedSiteHost, item.trackerHost, true)
                                        } else {
                                            val existing = item.siteException
                                            if (existing != null && existing.allowTracker) {
                                                onRemoveSiteTrackerException(normalizedSiteHost, item.trackerHost)
                                            } else {
                                                onSetSiteTrackerException(normalizedSiteHost, item.trackerHost, false)
                                            }
                                        }
                                        rulesDirty = true
                                    },
                                    onResetRule = {
                                        onRemoveSiteTrackerException(normalizedSiteHost, item.trackerHost)
                                        rulesDirty = true
                                    }
                                )
                            }
                        }

                        if (tab.recentTrackerLog.isNotEmpty()) {
                            item(key = "live_request_log") {
                                LiveTrackerLogCard(entries = tab.recentTrackerLog)
                            }
                        }
                    }
                }
            } else {
                AllSitesTrackerReportList(
                    siteTrackerStats = siteTrackerStats,
                    siteTrackerExceptions = siteTrackerExceptions,
                    onOpenSiteUrl = { url ->
                        onOpenSiteUrl(url)
                        onClose()
                    },
                    onDeleteSiteStats = onDeleteSiteStats,
                    onRequestClearAllStats = { showClearStatsConfirm = true },
                    onRemoveSiteTrackerException = onRemoveSiteTrackerException,
                    onRequestClearAllRules = { showClearRulesConfirm = true }
                )
            }
        }
    }

    if (showAddRuleDialog && !tab.isStartPage) {
        var domainInput by remember { mutableStateOf("") }
        var allowInstead by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text("Add Rule for $normalizedSiteHost") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter a third-party tracker or script domain to control specifically on $normalizedSiteHost.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = domainInput,
                        onValueChange = { domainInput = it },
                        label = { Text("Tracker domain") },
                        placeholder = { Text("e.g. analytics.example.com") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tracker_add_rule_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !allowInstead,
                            onClick = { allowInstead = false },
                            label = { Text("Force Block") }
                        )
                        FilterChip(
                            selected = allowInstead,
                            onClick = { allowInstead = true },
                            label = { Text("Allow on Site") }
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val cleaned = SwiftShieldEngine.normalizeHost(domainInput)
                        if (cleaned.isNotBlank() && cleaned.contains('.')) {
                            onSetSiteTrackerException(normalizedSiteHost, cleaned, allowInstead)
                            rulesDirty = true
                            showAddRuleDialog = false
                        }
                    },
                    enabled = domainInput.trim().contains('.'),
                    modifier = Modifier.testTag("tracker_add_rule_confirm")
                ) {
                    Text("Save Rule")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearStatsConfirm) {
        AlertDialog(
            onDismissRequest = { showClearStatsConfirm = false },
            title = { Text("Clear Site Tracker History?") },
            text = {
                Text("This removes the local leaderboard of blocked trackers across all visited sites. Your custom per-site rules will stay intact.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllSiteStats()
                        showClearStatsConfirm = false
                    },
                    modifier = Modifier.testTag("tracker_clear_stats_confirm")
                ) {
                    Text("Clear History")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearStatsConfirm = false }) { Text("Cancel") }
            }
        )
    }

    if (showClearRulesConfirm) {
        AlertDialog(
            onDismissRequest = { showClearRulesConfirm = false },
            title = { Text("Reset All Per-Site Rules?") },
            text = {
                Text("All custom per-site allow and force-block tracker exceptions will be deleted and restored to Fevro's default Shield rules.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearAllSiteExceptions()
                        showClearRulesConfirm = false
                    },
                    modifier = Modifier.testTag("tracker_clear_rules_confirm")
                ) {
                    Text("Reset Rules")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearRulesConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun InspectorSegmentTab(
    label: String,
    badgeCount: Int,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0f),
        shadowElevation = 0.dp,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (badgeCount > 0) {
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                ) {
                    Text(
                        text = "$badgeCount",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StartPageInspectorEmptyCard(
    monitoredSitesCount: Int,
    onSwitchToAllSites: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(52.dp)
                    .clip(CircleShape)
                    .background(ShieldEmerald.copy(alpha = 0.12f))
            ) {
                Icon(
                    imageVector = Icons.Filled.Public,
                    contentDescription = null,
                    tint = ShieldEmerald,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = "Open a Website to Inspect Live Trackers",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "You're currently on the Start Page. Visit any site to see its Privacy Grade, tracker companies, and granular per-site allow/block rules.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (monitoredSitesCount > 0) {
                FilledTonalButton(
                    onClick = onSwitchToAllSites,
                    modifier = Modifier.testTag("tracker_empty_open_all_sites")
                ) {
                    Text("View Global Report ($monitoredSitesCount sites)")
                }
            }
        }
    }
}
