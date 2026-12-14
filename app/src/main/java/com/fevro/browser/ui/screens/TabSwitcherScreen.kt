package com.fevro.browser.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.DriveFileMove
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SelectAll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.fevro.browser.data.BrowserWorkspace
import com.fevro.browser.data.TabLayoutMode
import com.fevro.browser.data.TabSleepTimeout
import com.fevro.browser.data.WorkspaceIcon
import com.fevro.browser.localization.LocalAppStrings
import com.fevro.browser.ui.components.IncognitoLockVeil
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.viewmodel.TabGroup
import com.fevro.browser.viewmodel.TabGroupColor
import com.fevro.browser.viewmodel.TabSession
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Power Tab Switcher with:
 * - Standard & Incognito mode segments
 * - Named Categories / Color-Coded Tab Groups with horizontal Category Filter Bar
 * - Prominent visual group membership badges & colored accent indicators on every tab card/row
 * - Long-press Drag-and-Drop reordering with haptic feedback + quick reorder controls
 * - Multi-Select Bulk Closing & Grouping
 * - Visual Thumbnail Grid and Compact List modes
 */
@Composable
fun TabSwitcherScreen(
    tabs: List<TabSession>,
    archivedTabs: List<TabSession> = emptyList(),
    tabGroups: List<TabGroup>,
    activeTabId: String,
    isIncognitoSegment: Boolean,
    searchQuery: String = "",
    canUndoClosedTabs: Boolean = false,
    activeGroupFilterId: String?,
    layoutMode: TabLayoutMode,
    isMultiSelectMode: Boolean,
    selectedTabIds: Set<String>,
    confirmCloseAllTabs: Boolean = true,
    onSegmentChange: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit = {},
    onUndoCloseTab: () -> Unit = {},
    onFilterGroupChange: (String?) -> Unit,
    onToggleLayoutMode: () -> Unit,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onCloseDuplicates: (isIncognito: Boolean) -> Unit = {},
    onRestoreArchivedTab: (String) -> Unit = {},
    onRestoreAllArchivedTabs: () -> Unit = {},
    onCloseArchivedTab: (String) -> Unit = {},
    onCloseAllArchivedTabs: () -> Unit = {},
    onCreateNewTab: (isIncognito: Boolean, groupId: String?) -> Unit,
    onReorderTab: (fromId: String, toId: String) -> Unit,
    onToggleMultiSelect: (Boolean) -> Unit,
    onToggleTabSelected: (String) -> Unit,
    onSelectAll: () -> Unit,
    onCloseSelected: () -> Unit,
    onCloseOthers: () -> Unit,
    onCloseAll: () -> Unit,
    onCreateGroup: (name: String, color: TabGroupColor, tabIds: Set<String>, isIncognito: Boolean) -> Unit,
    onAutoGroupBySite: (isIncognito: Boolean) -> Unit = {},
    onAssignTabToGroup: (tabId: String, groupId: String?) -> Unit,
    onRenameRecolorGroup: (groupId: String, name: String, color: TabGroupColor) -> Unit,
    onToggleGroupCollapsed: (groupId: String) -> Unit,
    onSetAllGroupsCollapsed: (isIncognito: Boolean, collapsed: Boolean) -> Unit = { _, _ -> },
    onUngroupCategory: (groupId: String) -> Unit,
    onCloseGroup: (groupId: String) -> Unit,
    onTogglePinTab: (tabId: String) -> Unit = {},
    onDuplicateTab: (tabId: String) -> Unit = {},
    onToggleMuteTab: (tabId: String) -> Unit = {},
    workspaces: List<BrowserWorkspace> = listOf(BrowserWorkspace.DEFAULT),
    activeWorkspaceId: String = BrowserWorkspace.DEFAULT_ID,
    onSelectWorkspace: (String) -> Unit = {},
    onCreateWorkspace: (String, TabGroupColor, WorkspaceIcon, Boolean, String) -> Unit = { _, _, _, _, _ -> },
    onUpdateWorkspace: (String, String, TabGroupColor, WorkspaceIcon, Boolean, String) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteWorkspace: (String) -> Unit = {},
    onMoveTabToWorkspace: (String, String) -> Unit = { _, _ -> },
    onMoveTabsToWorkspace: (Set<String>, String) -> Unit = { _, _ -> },
    onMoveGroupToWorkspace: (String, String) -> Unit = { _, _ -> },
    activeWebViewPoolCount: Int = 0,
    memorySaverEnabled: Boolean = true,
    tabSleepTimeout: TabSleepTimeout = TabSleepTimeout.MIN_30,
    onMemorySaverConfigChange: (Boolean, TabSleepTimeout) -> Unit = { _, _ -> },
    onHibernateIdleTabs: () -> Unit = {},
    onSuspendOtherWorkspaces: () -> Unit = {},
    onSuspendTab: (String) -> Unit = {},
    onSuspendTabs: (Set<String>) -> Unit = {},
    onSuspendGroupTabs: (String) -> Unit = {},
    onWakeTab: (String) -> Unit = {},
    onWakeAllSuspendedTabs: (Boolean) -> Unit = {},
    isIncognitoLocked: Boolean = false,
    onUnlockIncognito: () -> Unit = {},
    onCloseAllIncognitoFromLock: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val strings = LocalAppStrings.current
    val activeWorkspace = remember(workspaces, activeWorkspaceId) {
        workspaces.firstOrNull { it.id == activeWorkspaceId } ?: BrowserWorkspace.DEFAULT
    }
    val allSegmentTabs = remember(tabs, isIncognitoSegment, activeWorkspaceId) {
        tabs
            .filter {
                it.isIncognito == isIncognitoSegment &&
                    !it.isArchived &&
                    (isIncognitoSegment || it.workspaceId == activeWorkspaceId)
            }
            .sortedWith(compareByDescending<TabSession> { it.isPinned }.thenBy { it.orderIndex })
    }
    val duplicateCount = remember(allSegmentTabs) {
        val urls = allSegmentTabs
            .filter { !it.isStartPage }
            .map { it.url.trim().lowercase().trimEnd('/') }
        urls.size - urls.toSet().size
    }
    val segmentGroups = remember(tabGroups, isIncognitoSegment, activeWorkspaceId) {
        tabGroups.filter {
            it.isIncognito == isIncognitoSegment &&
                (isIncognitoSegment || it.workspaceId == activeWorkspaceId)
        }
    }
    val suspendedSegmentCount = remember(allSegmentTabs) {
        allSegmentTabs.count { it.isSleeping }
    }
    val pinnedSegmentCount = remember(allSegmentTabs) {
        allSegmentTabs.count { it.isPinned }
    }
    val liveSegmentCount = remember(allSegmentTabs, activeWebViewPoolCount) {
        val nonSleepingWebTabs = allSegmentTabs.count { !it.isSleeping && !it.isStartPage }
        if (nonSleepingWebTabs > 0) nonSleepingWebTabs else activeWebViewPoolCount.coerceAtMost(allSegmentTabs.size)
    }
    val suspendableSegmentCount = remember(allSegmentTabs, activeTabId) {
        allSegmentTabs.count { !it.isSleeping && !it.isPinned && !it.isStartPage && it.id != activeTabId }
    }
    val otherWorkspaceSuspendableCount = remember(tabs, activeWorkspaceId, activeTabId, isIncognitoSegment) {
        if (isIncognitoSegment) 0
        else tabs.count {
            !it.isIncognito &&
                !it.isArchived &&
                !it.isSleeping &&
                !it.isPinned &&
                !it.isStartPage &&
                it.id != activeTabId &&
                it.workspaceId != activeWorkspaceId
        }
    }

    // Optional quick status filter: null = all, "sleeping" = suspended tabs only, "pinned" = pinned tabs only
    var statusFilter by remember(isIncognitoSegment, activeWorkspaceId) { mutableStateOf<String?>(null) }

    val normalizedQuery = remember(searchQuery) { searchQuery.trim() }
    val segmentTabs = remember(allSegmentTabs, segmentGroups, normalizedQuery, statusFilter) {
        val statusFiltered = when (statusFilter) {
            "sleeping" -> allSegmentTabs.filter { it.isSleeping }
            "pinned" -> allSegmentTabs.filter { it.isPinned }
            else -> allSegmentTabs
        }
        if (normalizedQuery.isEmpty()) {
            statusFiltered
        } else {
            val groupNamesById = segmentGroups.associate { it.id to it.name }
            statusFiltered.filter { tab ->
                tab.title.contains(normalizedQuery, ignoreCase = true) ||
                    tab.displayHost.contains(normalizedQuery, ignoreCase = true) ||
                    tab.url.contains(normalizedQuery, ignoreCase = true) ||
                    (tab.groupId != null && groupNamesById[tab.groupId]?.contains(normalizedQuery, ignoreCase = true) == true)
            }
        }
    }
    val visibleGroups = remember(segmentGroups, segmentTabs, activeGroupFilterId, normalizedQuery, statusFilter) {
        val base = if (activeGroupFilterId == null) segmentGroups
        else segmentGroups.filter { it.id == activeGroupFilterId }
        if (normalizedQuery.isEmpty() && statusFilter == null) base
        else base.filter { grp -> segmentTabs.any { it.groupId == grp.id } }
    }
    val ungroupedTabs = remember(segmentTabs, segmentGroups, activeGroupFilterId) {
        if (activeGroupFilterId != null) {
            emptyList()
        } else {
            val validGroupIds = segmentGroups.map { it.id }.toSet()
            segmentTabs.filter { it.groupId == null || it.groupId !in validGroupIds }
        }
    }
    val normalCount = remember(tabs) { tabs.count { !it.isIncognito && !it.isArchived } }
    val incognitoCount = remember(tabs) { tabs.count { it.isIncognito } }

    var showOverflowMenu by remember { mutableStateOf(false) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var createGroupTargetTabIds by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingGroup by remember { mutableStateOf<TabGroup?>(null) }
    var moveGroupToWorkspaceTarget by remember { mutableStateOf<TabGroup?>(null) }
    var moveTabTarget by remember { mutableStateOf<TabSession?>(null) }
    var showBulkMoveWorkspaceDialog by remember { mutableStateOf(false) }
    var showMemorySaverDialog by remember { mutableStateOf(false) }
    var showConfirmCloseAllDialog by remember { mutableStateOf(false) }
    var isArchivedSectionExpanded by remember { mutableStateOf(false) }
    var showWorkspaceEditor by remember { mutableStateOf(false) }
    var editingWorkspaceTarget by remember { mutableStateOf<BrowserWorkspace?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Standard / Private Segmented Pill
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        ) {
                            Row(modifier = Modifier.padding(3.dp)) {
                                SegmentTabPill(
                                    label = "${strings.tabsLabel} ($normalCount)",
                                    selected = !isIncognitoSegment,
                                    onClick = { onSegmentChange(false) },
                                    tag = "segment_normal_tabs"
                                )
                                SegmentTabPill(
                                    label = "${strings.privateMode} ($incognitoCount)",
                                    selected = isIncognitoSegment,
                                    onClick = { onSegmentChange(true) },
                                    tag = "segment_incognito_tabs"
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onToggleLayoutMode,
                                modifier = Modifier.testTag("tab_layout_toggle")
                            ) {
                                Icon(
                                    imageVector = if (layoutMode == TabLayoutMode.GRID) Icons.Filled.ViewList else Icons.Filled.GridView,
                                    contentDescription = "Switch tab grid or list view"
                                )
                            }
                            IconButton(
                                onClick = { onToggleMultiSelect(!isMultiSelectMode) },
                                modifier = Modifier.testTag("tab_multiselect_toggle")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Checklist,
                                    contentDescription = "Select multiple tabs",
                                    tint = if (isMultiSelectMode) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier.testTag("tab_switcher_more")
                                ) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "More tab options")
                                }
                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = { Text("Create Category / Group") },
                                        leadingIcon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            createGroupTargetTabIds = if (selectedTabIds.isNotEmpty()) {
                                                selectedTabIds
                                            } else {
                                                setOfNotNull(segmentTabs.firstOrNull { it.id == activeTabId }?.id ?: segmentTabs.firstOrNull()?.id)
                                            }
                                            showCreateGroupDialog = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Auto-group Tabs by Site") },
                                        leadingIcon = { Icon(Icons.Filled.AutoAwesome, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onAutoGroupBySite(isIncognitoSegment)
                                        }
                                    )
                                    if (segmentGroups.isNotEmpty()) {
                                        val allCollapsed = segmentGroups.all { it.isCollapsed }
                                        DropdownMenuItem(
                                            text = { Text(if (allCollapsed) "Expand All Groups" else "Collapse All Groups") },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = if (allCollapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                                                    contentDescription = null
                                                )
                                            },
                                            onClick = {
                                                showOverflowMenu = false
                                                onSetAllGroupsCollapsed(isIncognitoSegment, !allCollapsed)
                                            },
                                            modifier = Modifier.testTag("tab_menu_toggle_all_groups")
                                        )
                                    }
                                    if (!isIncognitoSegment && otherWorkspaceSuspendableCount > 0) {
                                        DropdownMenuItem(
                                            text = { Text("Suspend Other Workspaces ($otherWorkspaceSuspendableCount)") },
                                            leadingIcon = { Icon(Icons.Filled.Bedtime, contentDescription = null) },
                                            onClick = {
                                                showOverflowMenu = false
                                                onSuspendOtherWorkspaces()
                                            },
                                            modifier = Modifier.testTag("tab_menu_suspend_other_spaces")
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (duplicateCount > 0) "Close Duplicates ($duplicateCount)"
                                                else "Close Duplicate Tabs"
                                            )
                                        },
                                        enabled = duplicateCount > 0,
                                        leadingIcon = { Icon(Icons.Filled.ContentCopy, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onCloseDuplicates(isIncognitoSegment)
                                        },
                                        modifier = Modifier.testTag("tab_menu_close_duplicates")
                                    )
                                    DropdownMenuItem(
                                        text = { Text("Close Other Tabs") },
                                        leadingIcon = { Icon(Icons.Filled.Close, contentDescription = null) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onCloseOthers()
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = { Text(if (isIncognitoSegment) "Close All Incognito" else "Close All Tabs") },
                                        leadingIcon = {
                                            Icon(
                                                Icons.Filled.DeleteSweep,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        },
                                        onClick = {
                                            showOverflowMenu = false
                                            if (confirmCloseAllTabs && allSegmentTabs.size > 1) {
                                                showConfirmCloseAllDialog = true
                                            } else {
                                                onCloseAll()
                                            }
                                        }
                                    )
                                }
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.testTag("tab_switcher_close")
                            ) {
                                Icon(Icons.Filled.Close, contentDescription = "Close tab switcher")
                            }
                        }
                    }

                    // Customizable Workspaces Switcher Bar (Normal segment)
                    if (!isIncognitoSegment) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp)
                                .padding(bottom = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            workspaces.forEach { ws ->
                                val selected = ws.id == activeWorkspaceId
                                val count = tabs.count { !it.isIncognito && !it.isArchived && it.workspaceId == ws.id }
                                Surface(
                                    onClick = { onSelectWorkspace(ws.id) },
                                    shape = RoundedCornerShape(50),
                                    color = if (selected) ws.color.color.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                    border = BorderStroke(
                                        if (selected) 1.25.dp else 0.75.dp,
                                        if (selected) ws.color.color else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                                    ),
                                    modifier = Modifier.testTag("workspace_chip_${ws.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(
                                            start = 10.dp,
                                            end = if (selected) 6.dp else 11.dp,
                                            top = 6.dp,
                                            bottom = 6.dp
                                        ),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = workspaceIconVector(ws.icon),
                                            contentDescription = null,
                                            tint = ws.color.color,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "${ws.name} ($count)",
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                            ),
                                            color = if (selected) ws.color.color else MaterialTheme.colorScheme.onSurface
                                        )
                                        if (selected) {
                                            IconButton(
                                                onClick = {
                                                    editingWorkspaceTarget = ws
                                                    showWorkspaceEditor = true
                                                },
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .testTag("workspace_edit_${ws.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Tune,
                                                    contentDescription = "Customize workspace",
                                                    tint = ws.color.color,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            Surface(
                                onClick = {
                                    editingWorkspaceTarget = null
                                    showWorkspaceEditor = true
                                },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                modifier = Modifier.testTag("workspace_add_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = "New Workspace", modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "Space",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Minimalist Pill Tab Search Bar
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            0.75.dp,
                            if (searchQuery.isNotEmpty()) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp)
                            .padding(bottom = 10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = strings.searchTabsHint,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                BasicTextField(
                                    value = searchQuery,
                                    onValueChange = onSearchQueryChange,
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("tab_search_input")
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier
                                        .size(22.dp)
                                        .testTag("tab_search_clear")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Clear tab search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Named Categories Filter & Quick-Create Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CategoryFilterPill(
                            label = strings.filterAll,
                            count = allSegmentTabs.size,
                            accentColor = MaterialTheme.colorScheme.primary,
                            showDot = false,
                            selected = activeGroupFilterId == null && statusFilter == null,
                            tag = "category_filter_all",
                            onClick = {
                                statusFilter = null
                                onFilterGroupChange(null)
                            }
                        )

                        if (suspendedSegmentCount > 0) {
                            CategoryFilterPill(
                                label = "Sleeping",
                                count = suspendedSegmentCount,
                                accentColor = ShieldEmerald,
                                showDot = true,
                                selected = statusFilter == "sleeping",
                                tag = "category_filter_sleeping",
                                onClick = {
                                    statusFilter = if (statusFilter == "sleeping") null else "sleeping"
                                    onFilterGroupChange(null)
                                }
                            )
                        }

                        if (pinnedSegmentCount > 0) {
                            CategoryFilterPill(
                                label = "Pinned",
                                count = pinnedSegmentCount,
                                accentColor = MaterialTheme.colorScheme.tertiary,
                                showDot = true,
                                selected = statusFilter == "pinned",
                                tag = "category_filter_pinned",
                                onClick = {
                                    statusFilter = if (statusFilter == "pinned") null else "pinned"
                                    onFilterGroupChange(null)
                                }
                            )
                        }

                        segmentGroups.forEach { group ->
                            val count = allSegmentTabs.count { it.groupId == group.id }
                            CategoryFilterPill(
                                label = group.name,
                                count = count,
                                accentColor = group.color.color,
                                showDot = true,
                                selected = activeGroupFilterId == group.id && statusFilter == null,
                                tag = "category_filter_${group.id}",
                                onClick = {
                                    statusFilter = null
                                    onFilterGroupChange(group.id)
                                }
                            )
                        }

                        // Compact "+ New" Category pill
                        Surface(
                            onClick = {
                                createGroupTargetTabIds = if (selectedTabIds.isNotEmpty()) {
                                    selectedTabIds
                                } else {
                                    setOfNotNull(
                                        allSegmentTabs.firstOrNull { it.id == activeTabId && it.groupId == null }?.id
                                            ?: allSegmentTabs.firstOrNull { it.id == activeTabId }?.id
                                    )
                                }
                                showCreateGroupDialog = true
                            },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("tab_new_category_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "New",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // One-tap Auto-group by site pill
                        Surface(
                            onClick = { onAutoGroupBySite(isIncognitoSegment) },
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                            modifier = Modifier.testTag("tab_auto_group_site_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = "Auto-group by site",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Auto-group",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // One-tap Close Duplicates chip when duplicate URLs exist
                        if (duplicateCount > 0) {
                            Surface(
                                onClick = { onCloseDuplicates(isIncognitoSegment) },
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier.testTag("tab_close_duplicates_chip")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.ContentCopy,
                                        contentDescription = "Close duplicate tabs",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Close duplicates ($duplicateCount)",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }

                        // Quick Memory Saver Settings chip
                        Surface(
                            onClick = { showMemorySaverDialog = true },
                            shape = RoundedCornerShape(50),
                            color = if (suspendedSegmentCount > 0) ShieldEmerald.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f),
                            border = BorderStroke(
                                0.75.dp,
                                if (suspendedSegmentCount > 0) ShieldEmerald.copy(alpha = 0.4f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                            ),
                            modifier = Modifier.testTag("tab_memory_saver_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Memory,
                                    contentDescription = "Memory Saver settings",
                                    tint = if (suspendedSegmentCount > 0) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (suspendedSegmentCount > 0) "Sleeping ($suspendedSegmentCount)" else "Memory",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (suspendedSegmentCount > 0) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        },
        bottomBar = {
            if (isMultiSelectMode) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 6.dp,
                    shadowElevation = 10.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onSelectAll,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("bulk_select_all_button")
                        ) {
                            Icon(Icons.Filled.SelectAll, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("All", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                createGroupTargetTabIds = selectedTabIds
                                showCreateGroupDialog = true
                            },
                            enabled = selectedTabIds.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("bulk_group_button")
                        ) {
                            Icon(Icons.Filled.CreateNewFolder, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Group", maxLines = 1)
                        }
                        if (!isIncognitoSegment && workspaces.size > 1) {
                            OutlinedButton(
                                onClick = { showBulkMoveWorkspaceDialog = true },
                                enabled = selectedTabIds.isNotEmpty(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                                modifier = Modifier.testTag("bulk_move_workspace_button")
                            ) {
                                Icon(Icons.Filled.DriveFileMove, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Space", maxLines = 1)
                            }
                        }
                        OutlinedButton(
                            onClick = { onSuspendTabs(selectedTabIds) },
                            enabled = selectedTabIds.isNotEmpty(),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("bulk_suspend_button")
                        ) {
                            Icon(Icons.Filled.Bedtime, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Sleep", maxLines = 1)
                        }
                        Button(
                            onClick = onCloseSelected,
                            enabled = selectedTabIds.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("bulk_close_button")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Close (${selectedTabIds.size})", maxLines = 1)
                        }
                    }
                }
            } else {
                // Sleek bottom bar matching reference: "Undo close" pill + vibrant "+ New Tab" pill
                Surface(
                    color = MaterialTheme.colorScheme.background.copy(alpha = 0.96f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = onUndoCloseTab,
                            enabled = canUndoClosedTabs,
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(
                                alpha = if (canUndoClosedTabs) 0.9f else 0.45f
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (canUndoClosedTabs) ShieldEmerald.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("tab_undo_close_button")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            ) {
                                Text(
                                    text = "Undo close",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (canUndoClosedTabs) ShieldEmerald
                                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                )
                            }
                        }

                        val activeGroupName = activeGroupFilterId?.let { id ->
                            segmentGroups.firstOrNull { it.id == id }?.name
                        }
                        Button(
                            onClick = { onCreateNewTab(isIncognitoSegment, activeGroupFilterId) },
                            shape = RoundedCornerShape(50),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("new_tab_fab")
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(19.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = when {
                                    activeGroupName != null -> "New in $activeGroupName"
                                    isIncognitoSegment -> strings.privateMode
                                    else -> strings.newTab
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (isIncognitoSegment && isIncognitoLocked) {
            IncognitoLockVeil(
                privateTabCount = incognitoCount,
                onUnlocked = onUnlockIncognito,
                onClosePrivateTabs = onCloseAllIncognitoFromLock,
                modifier = Modifier.padding(innerPadding)
            )
        } else if (segmentTabs.isEmpty() && normalizedQuery.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "No matching tabs",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "No open tabs match \"$normalizedQuery\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(onClick = { onSearchQueryChange("") }) {
                        Text("Clear Search")
                    }
                }
            }
        } else if (segmentTabs.isEmpty() && segmentGroups.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(32.dp)
                ) {
                    Icon(
                        imageVector = if (isIncognitoSegment) Icons.Filled.VisibilityOff else workspaceIconVector(activeWorkspace.icon),
                        contentDescription = null,
                        tint = if (isIncognitoSegment) MaterialTheme.colorScheme.primary else activeWorkspace.color.color,
                        modifier = Modifier.size(56.dp)
                    )
                    Text(
                        text = if (isIncognitoSegment) "No Private Tabs Open" else "No Tabs in ${activeWorkspace.name}",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = if (isIncognitoSegment) {
                            "Tap below to open a private tab that leaves no history or cookies behind."
                        } else {
                            "Open a new tab here, or move tabs and groups into ${activeWorkspace.name} from other workspaces."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = { onCreateNewTab(isIncognitoSegment, null) }) {
                        Icon(Icons.Filled.Add, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isIncognitoSegment) "Open Private Tab" else "Open New Tab")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 0. Memory Saver Telemetry & One-Tap Suspension Strip
                if (normalizedQuery.isEmpty() && allSegmentTabs.isNotEmpty()) {
                    item(key = "memory_saver_strip") {
                        MemorySaverControlCard(
                            liveTabCount = liveSegmentCount,
                            suspendedTabCount = suspendedSegmentCount,
                            suspendableCount = suspendableSegmentCount,
                            memorySaverEnabled = memorySaverEnabled,
                            tabSleepTimeout = tabSleepTimeout,
                            onSuspendIdleNow = onHibernateIdleTabs,
                            onOpenSettings = { showMemorySaverDialog = true }
                        )
                    }
                }

                // 1. Named Color-Coded Collapsible Tab Categories / Groups
                visibleGroups.forEach { group ->
                    val groupTabs = segmentTabs.filter { it.groupId == group.id }
                    val groupSuspendedCount = groupTabs.count { it.isSleeping }
                    val groupCanSuspend = groupTabs.any { !it.isSleeping && !it.isPinned && !it.isStartPage && it.id != activeTabId }
                    item(key = "group_header_${group.id}") {
                        TabGroupHeaderCard(
                            group = group,
                            tabCount = groupTabs.size,
                            suspendedCount = groupSuspendedCount,
                            canSuspendTabs = groupCanSuspend,
                            canMoveToWorkspace = !isIncognitoSegment && workspaces.size > 1,
                            onToggleCollapse = { onToggleGroupCollapsed(group.id) },
                            onAddTabInGroup = { onCreateNewTab(isIncognitoSegment, group.id) },
                            onEditGroup = { editingGroup = group },
                            onSuspendGroup = { onSuspendGroupTabs(group.id) },
                            onMoveGroupToWorkspace = { moveGroupToWorkspaceTarget = group },
                            onUngroup = { onUngroupCategory(group.id) },
                            onCloseGroup = { onCloseGroup(group.id) }
                        )
                    }
                    if (!group.isCollapsed) {
                        if (groupTabs.isEmpty()) {
                            item(key = "grp_empty_${group.id}") {
                                Surface(
                                    onClick = { onCreateNewTab(isIncognitoSegment, group.id) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = group.color.color.copy(alpha = 0.06f),
                                    border = BorderStroke(1.dp, group.color.color.copy(alpha = 0.28f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null,
                                            tint = group.color.color,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "No tabs in ${group.name} yet — tap to open one, or tap the folder icon on any tab to move it here.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        } else if (layoutMode == TabLayoutMode.GRID) {
                            val rows = groupTabs.chunked(2)
                            items(rows.size, key = { "grp_${group.id}_row_$it" }) { rowIdx ->
                                val pair = rows[rowIdx]
                                TabGridRow(
                                    pair = pair,
                                    allOrderedTabs = segmentTabs,
                                    activeTabId = activeTabId,
                                    group = group,
                                    isMultiSelectMode = isMultiSelectMode,
                                    selectedTabIds = selectedTabIds,
                                    onSelectTab = onSelectTab,
                                    onCloseTab = onCloseTab,
                                    onToggleSelect = onToggleTabSelected,
                                    onMoveToGroup = { moveTabTarget = it },
                                    onReorderTab = onReorderTab
                                )
                            }
                        } else {
                            items(groupTabs, key = { "grp_list_${it.id}" }) { tab ->
                                TabListRowCard(
                                    tab = tab,
                                    allOrderedTabs = segmentTabs,
                                    isActive = tab.id == activeTabId,
                                    group = group,
                                    isMultiSelectMode = isMultiSelectMode,
                                    isSelected = tab.id in selectedTabIds,
                                    onSelect = { onSelectTab(tab.id) },
                                    onClose = { onCloseTab(tab.id) },
                                    onToggleSelect = { onToggleTabSelected(tab.id) },
                                    onMoveToGroup = { moveTabTarget = tab },
                                    onReorderTab = onReorderTab
                                )
                            }
                        }
                    }
                }

                // 2. Ungrouped Tabs (shown when no category filter is active)
                if (ungroupedTabs.isNotEmpty() && visibleGroups.isNotEmpty()) {
                    item(key = "ungrouped_header") {
                        Text(
                            text = "Ungrouped Tabs (${ungroupedTabs.size})",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp, start = 4.dp)
                        )
                    }
                }

                if (layoutMode == TabLayoutMode.GRID) {
                    val rows = ungroupedTabs.chunked(2)
                    items(rows.size, key = { "ungrouped_row_$it" }) { rowIdx ->
                        TabGridRow(
                            pair = rows[rowIdx],
                            allOrderedTabs = segmentTabs,
                            activeTabId = activeTabId,
                            group = null,
                            isMultiSelectMode = isMultiSelectMode,
                            selectedTabIds = selectedTabIds,
                            onSelectTab = onSelectTab,
                            onCloseTab = onCloseTab,
                            onToggleSelect = onToggleTabSelected,
                            onMoveToGroup = { moveTabTarget = it },
                            onReorderTab = onReorderTab
                        )
                    }
                } else {
                    items(ungroupedTabs, key = { "list_${it.id}" }) { tab ->
                        TabListRowCard(
                            tab = tab,
                            allOrderedTabs = segmentTabs,
                            isActive = tab.id == activeTabId,
                            group = null,
                            isMultiSelectMode = isMultiSelectMode,
                            isSelected = tab.id in selectedTabIds,
                            onSelect = { onSelectTab(tab.id) },
                            onClose = { onCloseTab(tab.id) },
                            onToggleSelect = { onToggleTabSelected(tab.id) },
                            onMoveToGroup = { moveTabTarget = tab },
                            onReorderTab = onReorderTab
                        )
                    }
                }

                // 3. Collapsible Auto-Archived Inactive Tabs Section (Normal segment only)
                if (!isIncognitoSegment && archivedTabs.isNotEmpty() && normalizedQuery.isEmpty()) {
                    item(key = "archived_tabs_header") {
                        Spacer(Modifier.height(6.dp))
                        Surface(
                            onClick = { isArchivedSectionExpanded = !isArchivedSectionExpanded },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tab_archived_section_header")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Archive,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Archived Tabs (${archivedTabs.size})",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        text = "Inactive tabs tucked away to keep your tab bar tidy",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = if (isArchivedSectionExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (isArchivedSectionExpanded) "Collapse archived tabs" else "Expand archived tabs",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (isArchivedSectionExpanded) {
                        item(key = "archived_tabs_actions") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = onRestoreAllArchivedTabs,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("tab_archived_restore_all")
                                ) {
                                    Icon(Icons.Filled.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Restore All")
                                }
                                OutlinedButton(
                                    onClick = onCloseAllArchivedTabs,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("tab_archived_clear_all")
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteSweep,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text("Close All", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        items(archivedTabs, key = { "archived_${it.id}" }) { archived ->
                            Surface(
                                onClick = { onRestoreArchivedTab(archived.id) },
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("archived_tab_row_${archived.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Public,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = archived.title.ifBlank { archived.displayHost },
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = archived.displayHost,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    TextButton(
                                        onClick = { onRestoreArchivedTab(archived.id) },
                                        modifier = Modifier.testTag("restore_archived_${archived.id}")
                                    ) {
                                        Text("Restore")
                                    }
                                    IconButton(
                                        onClick = { onCloseArchivedTab(archived.id) },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .testTag("close_archived_${archived.id}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Delete archived tab",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showWorkspaceEditor) {
        val target = editingWorkspaceTarget
        WorkspaceEditorDialog(
            editingWorkspace = target,
            onDismiss = {
                showWorkspaceEditor = false
                editingWorkspaceTarget = null
            },
            onSave = { name, color, icon, autoSuspendOnSwitch, defaultHomeUrl ->
                if (target != null) {
                    onUpdateWorkspace(target.id, name, color, icon, autoSuspendOnSwitch, defaultHomeUrl)
                } else {
                    onCreateWorkspace(name, color, icon, autoSuspendOnSwitch, defaultHomeUrl)
                }
            },
            onDelete = if (target != null && !target.isDefault) {
                { onDeleteWorkspace(target.id) }
            } else {
                null
            }
        )
    }

    if (showMemorySaverDialog) {
        MemorySaverConfigDialog(
            liveTabCount = liveSegmentCount,
            suspendedTabCount = suspendedSegmentCount,
            suspendableCount = suspendableSegmentCount,
            otherWorkspaceSuspendableCount = otherWorkspaceSuspendableCount,
            memorySaverEnabled = memorySaverEnabled,
            tabSleepTimeout = tabSleepTimeout,
            onUpdateConfig = onMemorySaverConfigChange,
            onSuspendIdleNow = onHibernateIdleTabs,
            onSuspendOtherWorkspaces = onSuspendOtherWorkspaces,
            onWakeAllSuspended = { onWakeAllSuspendedTabs(isIncognitoSegment) },
            onDismiss = { showMemorySaverDialog = false }
        )
    }

    if (showBulkMoveWorkspaceDialog && !isIncognitoSegment && workspaces.size > 1) {
        MoveToWorkspaceDialog(
            title = "Move ${selectedTabIds.size} ${if (selectedTabIds.size == 1) "Tab" else "Tabs"}",
            subtitle = "Choose a workspace to move the selected tabs into.",
            workspaces = workspaces,
            currentWorkspaceId = activeWorkspaceId,
            onSelectWorkspace = { targetWsId ->
                onMoveTabsToWorkspace(selectedTabIds, targetWsId)
            },
            onDismiss = { showBulkMoveWorkspaceDialog = false }
        )
    }

    moveGroupToWorkspaceTarget?.let { group ->
        MoveToWorkspaceDialog(
            title = "Move \"${group.name}\"",
            subtitle = "Move this tab group and all its tabs to another workspace.",
            workspaces = workspaces,
            currentWorkspaceId = group.workspaceId,
            onSelectWorkspace = { targetWsId ->
                onMoveGroupToWorkspace(group.id, targetWsId)
            },
            onDismiss = { moveGroupToWorkspaceTarget = null }
        )
    }

    // Confirm Close All Tabs Dialog (when enabled in Preferences)
    if (showConfirmCloseAllDialog) {
        AlertDialog(
            onDismissRequest = { showConfirmCloseAllDialog = false },
            title = {
                Text(
                    if (isIncognitoSegment) "Close all private tabs?" else "Close all tabs?",
                    fontWeight = FontWeight.SemiBold
                )
            },
            text = {
                Text(
                    if (isIncognitoSegment) {
                        "This will close ${allSegmentTabs.size} private tabs and wipe their cookies and downloads."
                    } else {
                        "This will close all ${allSegmentTabs.size} open tabs in this list."
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showConfirmCloseAllDialog = false
                        onCloseAll()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_close_all_tabs_button")
                ) {
                    Text("Close All")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmCloseAllDialog = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    // Create New Named Category / Group Dialog
    if (showCreateGroupDialog) {
        TabGroupEditorDialog(
            title = "Create Tab Category",
            initialName = "",
            initialColor = TabGroupColor.COBALT,
            onDismiss = { showCreateGroupDialog = false },
            onSave = { name, color ->
                onCreateGroup(name, color, createGroupTargetTabIds, isIncognitoSegment)
                showCreateGroupDialog = false
            }
        )
    }

    // Rename / Recolor Existing Category Dialog
    editingGroup?.let { group ->
        TabGroupEditorDialog(
            title = "Edit Category",
            initialName = group.name,
            initialColor = group.color,
            onDismiss = { editingGroup = null },
            onSave = { name, color ->
                onRenameRecolorGroup(group.id, name, color)
                editingGroup = null
            }
        )
    }

    // Organize Tab Dialog (Pin, Suspend/Wake, Workspace, Tab Group)
    moveTabTarget?.let { tab ->
        TabQuickOrganizeDialog(
            tab = tab,
            isActiveTab = tab.id == activeTabId,
            segmentGroups = segmentGroups,
            workspaces = workspaces,
            onTogglePin = { onTogglePinTab(tab.id) },
            onDuplicate = { onDuplicateTab(tab.id) },
            onToggleMute = { onToggleMuteTab(tab.id) },
            onSuspendTab = { onSuspendTab(tab.id) },
            onWakeTab = { onWakeTab(tab.id) },
            onMoveToWorkspace = { wsId -> onMoveTabToWorkspace(tab.id, wsId) },
            onAssignToGroup = { groupId -> onAssignTabToGroup(tab.id, groupId) },
            onCreateNewGroup = {
                createGroupTargetTabIds = setOf(tab.id)
                showCreateGroupDialog = true
            },
            onDismiss = { moveTabTarget = null }
        )
    }
}

@Composable
private fun CategoryFilterPill(
    label: String,
    count: Int,
    accentColor: Color,
    showDot: Boolean,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = if (selected) accentColor.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accentColor else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            Text(
                text = "$label ($count)",
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SegmentTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = spring(),
        label = "segment_bg_$tag"
    )
    val fgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = spring(),
        label = "segment_fg_$tag"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier.testTag(tag)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            ),
            color = fgColor,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun TabGroupHeaderCard(
    group: TabGroup,
    tabCount: Int,
    suspendedCount: Int,
    canSuspendTabs: Boolean,
    canMoveToWorkspace: Boolean,
    onToggleCollapse: () -> Unit,
    onAddTabInGroup: () -> Unit,
    onEditGroup: () -> Unit,
    onSuspendGroup: () -> Unit,
    onMoveGroupToWorkspace: () -> Unit,
    onUngroup: () -> Unit,
    onCloseGroup: () -> Unit
) {
    var showGroupMenu by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = group.color.color.copy(alpha = 0.14f),
        border = BorderStroke(1.2.dp, group.color.color.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("tab_group_header_${group.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleCollapse)
                .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(group.color.color)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = group.name,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (suspendedCount > 0) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bedtime,
                            contentDescription = "Suspended tabs in group",
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            text = "$suspendedCount",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
            }
            Surface(
                shape = CircleShape,
                color = group.color.color.copy(alpha = 0.25f)
            ) {
                Text(
                    text = "$tabCount",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
            IconButton(
                onClick = onAddTabInGroup,
                modifier = Modifier
                    .size(36.dp)
                    .testTag("tab_group_add_${group.id}")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add tab to group", modifier = Modifier.size(18.dp))
            }
            Box {
                IconButton(
                    onClick = { showGroupMenu = true },
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("tab_group_more_${group.id}")
                ) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Group options", modifier = Modifier.size(18.dp))
                }
                DropdownMenu(
                    expanded = showGroupMenu,
                    onDismissRequest = { showGroupMenu = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Edit Name & Color") },
                        leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                        onClick = {
                            showGroupMenu = false
                            onEditGroup()
                        }
                    )
                    if (canSuspendTabs) {
                        DropdownMenuItem(
                            text = { Text("Suspend Group Tabs") },
                            leadingIcon = { Icon(Icons.Filled.Bedtime, contentDescription = null) },
                            onClick = {
                                showGroupMenu = false
                                onSuspendGroup()
                            },
                            modifier = Modifier.testTag("tab_group_suspend_${group.id}")
                        )
                    }
                    if (canMoveToWorkspace) {
                        DropdownMenuItem(
                            text = { Text("Move to Workspace") },
                            leadingIcon = { Icon(Icons.Filled.DriveFileMove, contentDescription = null) },
                            onClick = {
                                showGroupMenu = false
                                onMoveGroupToWorkspace()
                            },
                            modifier = Modifier.testTag("tab_group_move_workspace_${group.id}")
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Ungroup (Keep Tabs)") },
                        leadingIcon = { Icon(Icons.Filled.FolderOff, contentDescription = null) },
                        onClick = {
                            showGroupMenu = false
                            onUngroup()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Close Group Tabs", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error
                            )
                        },
                        onClick = {
                            showGroupMenu = false
                            onCloseGroup()
                        }
                    )
                }
            }
            Icon(
                imageVector = if (group.isCollapsed) Icons.Filled.ExpandMore else Icons.Filled.ExpandLess,
                contentDescription = if (group.isCollapsed) "Expand group" else "Collapse group"
            )
        }
    }
}

@Composable
private fun TabGridRow(
    pair: List<TabSession>,
    allOrderedTabs: List<TabSession>,
    activeTabId: String,
    group: TabGroup?,
    isMultiSelectMode: Boolean,
    selectedTabIds: Set<String>,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onToggleSelect: (String) -> Unit,
    onMoveToGroup: (TabSession) -> Unit,
    onReorderTab: (String, String) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        pair.forEach { tab ->
            TabGridCard(
                tab = tab,
                allOrderedTabs = allOrderedTabs,
                isActive = tab.id == activeTabId,
                group = group,
                isMultiSelectMode = isMultiSelectMode,
                isSelected = tab.id in selectedTabIds,
                onClick = {
                    if (isMultiSelectMode) onToggleSelect(tab.id) else onSelectTab(tab.id)
                },
                onClose = { onCloseTab(tab.id) },
                onMoveToGroup = { onMoveToGroup(tab) },
                onReorderTab = onReorderTab,
                modifier = Modifier.weight(1f)
            )
        }
        if (pair.size == 1) {
            Spacer(modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun TabGridCard(
    tab: TabSession,
    allOrderedTabs: List<TabSession>,
    isActive: Boolean,
    group: TabGroup?,
    isMultiSelectMode: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onClose: () -> Unit,
    onMoveToGroup: () -> Unit,
    onReorderTab: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val swipeCloseThresholdPx = with(LocalDensity.current) { 92.dp.toPx() }
    var dragOffsetX by remember { mutableFloatStateOf(0f) }
    var dragOffsetY by remember { mutableFloatStateOf(0f) }
    var swipeOffsetX by remember(tab.id) { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }

    val swipeProgress = (abs(swipeOffsetX) / swipeCloseThresholdPx).coerceIn(0f, 1f)
    val groupAccent = group?.color?.color
    val borderColor = when {
        swipeProgress > 0.25f -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
        isSelected -> MaterialTheme.colorScheme.primary
        isActive -> groupAccent ?: MaterialTheme.colorScheme.primary
        groupAccent != null -> groupAccent.copy(alpha = 0.65f)
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = if (isDragging) 8.dp else 0.dp,
        shadowElevation = if (isDragging) 12.dp else 0.dp,
        border = BorderStroke(
            width = if (isActive || isSelected || swipeProgress > 0.25f) 1.5.dp else 0.75.dp,
            color = if (isActive || isSelected || groupAccent != null || swipeProgress > 0.25f) borderColor else borderColor.copy(alpha = 0.6f)
        ),
        modifier = modifier
            .height(216.dp)
            .zIndex(if (isDragging) 10f else 0f)
            .offset { IntOffset((dragOffsetX + swipeOffsetX).roundToInt(), dragOffsetY.roundToInt()) }
            .alpha((1f - swipeProgress * 0.45f).coerceIn(0.45f, 1f))
            .pointerInput(tab.id, isMultiSelectMode, isDragging) {
                if (isMultiSelectMode) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (!isDragging && abs(swipeOffsetX) >= swipeCloseThresholdPx) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onClose()
                        }
                        swipeOffsetX = 0f
                    },
                    onDragCancel = { swipeOffsetX = 0f },
                    onHorizontalDrag = { _, dragAmount ->
                        if (!isDragging) {
                            swipeOffsetX += dragAmount
                        }
                    }
                )
            }
            .pointerInput(tab.id, allOrderedTabs) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        isDragging = true
                        swipeOffsetX = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragEnd = {
                        val currentIdx = allOrderedTabs.indexOfFirst { it.id == tab.id }
                        if (currentIdx != -1) {
                            val stepDelta = when {
                                dragOffsetY > 110f -> 2
                                dragOffsetY < -110f -> -2
                                dragOffsetX > 90f -> 1
                                dragOffsetX < -90f -> -1
                                else -> 0
                            }
                            val targetIdx = (currentIdx + stepDelta).coerceIn(0, allOrderedTabs.lastIndex)
                            if (targetIdx != currentIdx) {
                                onReorderTab(tab.id, allOrderedTabs[targetIdx].id)
                            }
                        }
                        dragOffsetX = 0f
                        dragOffsetY = 0f
                        isDragging = false
                    },
                    onDragCancel = {
                        dragOffsetX = 0f
                        dragOffsetY = 0f
                        isDragging = false
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetX += dragAmount.x
                        dragOffsetY += dragAmount.y
                    }
                )
            }
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("tab_card_${tab.id}")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Category Color Accent Band (Visual Group Membership Indicator)
            if (groupAccent != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(groupAccent)
                )
            }

            // Card Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        when {
                            isActive -> (groupAccent ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.16f)
                            groupAccent != null -> groupAccent.copy(alpha = 0.08f)
                            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                        }
                    )
                    .padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isMultiSelectMode) {
                    Icon(
                        imageVector = if (isSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                        contentDescription = "Select tab",
                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                } else if (tab.isPinned) {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = "Pinned tab",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                } else {
                    Icon(
                        imageVector = Icons.Filled.DragIndicator,
                        contentDescription = "Long press to drag",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                }

                Text(
                    text = tab.title.ifBlank { tab.displayHost },
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                if (tab.isMuted) {
                    Icon(
                        imageVector = Icons.Filled.VolumeOff,
                        contentDescription = "Muted",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(2.dp))
                }

                if (!isMultiSelectMode) {
                    IconButton(
                        onClick = onMoveToGroup,
                        modifier = Modifier.size(28.dp).testTag("tab_assign_group_${tab.id}")
                    ) {
                        Icon(
                            Icons.Filled.Folder,
                            contentDescription = "Assign tab to category",
                            tint = groupAccent ?: MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.size(28.dp).testTag("close_tab_${tab.id}")
                    ) {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Close tab",
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            // Live Thumbnail Preview or Clean Domain Placeholder + Floating Group Membership Badge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp, top = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                val bmp = tab.thumbnail
                if (bmp != null && !tab.isStartPage) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Tab preview for ${tab.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (tab.isSleeping) 0.56f else 1f)
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier
                            .padding(12.dp)
                            .alpha(if (tab.isSleeping) 0.65f else 1f)
                    ) {
                        Icon(
                            imageVector = when {
                                tab.isSleeping -> Icons.Filled.Bedtime
                                tab.isIncognito -> Icons.Filled.VisibilityOff
                                else -> Icons.Filled.Public
                            },
                            contentDescription = null,
                            tint = if (tab.isSleeping) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                (groupAccent ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.78f)
                            },
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = tab.displayHost,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                // Suspended RAM-Saving Indicator Pill at top-right
                if (tab.isSleeping) {
                    SuspendedTabBadge(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .testTag("tab_suspended_badge_${tab.id}")
                    )
                }

                // Visual Group Membership Pill Badge overlaid at bottom-left
                if (group != null) {
                    GroupMembershipBadge(
                        group = group,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp)
                            .testTag("tab_group_badge_${tab.id}")
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TabListRowCard(
    tab: TabSession,
    allOrderedTabs: List<TabSession>,
    isActive: Boolean,
    group: TabGroup?,
    isMultiSelectMode: Boolean,
    isSelected: Boolean,
    onSelect: () -> Unit,
    onClose: () -> Unit,
    onToggleSelect: () -> Unit,
    onMoveToGroup: () -> Unit,
    onReorderTab: (String, String) -> Unit
) {
    val idx = allOrderedTabs.indexOfFirst { it.id == tab.id }
    val groupAccent = group?.color?.color
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (!isMultiSelectMode && (value == SwipeToDismissBoxValue.StartToEnd || value == SwipeToDismissBoxValue.EndToStart)) {
                onClose()
                true
            } else {
                false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = !isMultiSelectMode,
        enableDismissFromEndToStart = !isMultiSelectMode,
        backgroundContent = {
            val alignment = if (dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd) {
                Alignment.CenterStart
            } else {
                Alignment.CenterEnd
            }
            Box(
                contentAlignment = alignment,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 20.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Swipe to close tab",
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Close",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }
        }
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (isActive) (groupAccent ?: MaterialTheme.colorScheme.primary).copy(alpha = 0.12f)
            else MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = if (isActive || isSelected) 1.5.dp else 1.dp,
                color = when {
                    isActive || isSelected -> groupAccent ?: MaterialTheme.colorScheme.primary
                    groupAccent != null -> groupAccent.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .clickable { if (isMultiSelectMode) onToggleSelect() else onSelect() }
                .testTag("tab_list_row_${tab.id}")
        ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isMultiSelectMode) {
                Icon(
                    imageVector = if (isSelected) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                    contentDescription = "Select tab",
                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (groupAccent != null) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(groupAccent)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (tab.isPinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Pinned tab",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = tab.title.ifBlank { tab.displayHost },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (tab.isSleeping) 0.72f else 1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (tab.isSleeping) {
                        SuspendedTabBadge(
                            compact = true,
                            modifier = Modifier.testTag("tab_list_suspended_badge_${tab.id}")
                        )
                    }
                    if (group != null) {
                        GroupMembershipBadge(
                            group = group,
                            modifier = Modifier.testTag("tab_list_group_badge_${tab.id}")
                        )
                    }
                    if (tab.isMuted) {
                        Icon(
                            imageVector = Icons.Filled.VolumeOff,
                            contentDescription = "Muted",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = tab.displayHost,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            if (!isMultiSelectMode) {
                if (idx > 0) {
                    IconButton(
                        onClick = { onReorderTab(tab.id, allOrderedTabs[idx - 1].id) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Filled.ArrowUpward, contentDescription = "Move tab up", modifier = Modifier.size(16.dp))
                    }
                }
                if (idx in 0 until allOrderedTabs.lastIndex) {
                    IconButton(
                        onClick = { onReorderTab(tab.id, allOrderedTabs[idx + 1].id) },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(Icons.Filled.ArrowDownward, contentDescription = "Move tab down", modifier = Modifier.size(16.dp))
                    }
                }
                IconButton(onClick = onMoveToGroup, modifier = Modifier.size(34.dp)) {
                    Icon(
                        Icons.Filled.Folder,
                        contentDescription = "Move to category",
                        tint = groupAccent ?: MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
                IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = "Close tab", modifier = Modifier.size(18.dp))
                }
            }
        }
        }
    }
}

@Composable
private fun GroupMembershipBadge(
    group: TabGroup,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, group.color.color.copy(alpha = 0.7f)),
        shadowElevation = 2.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(group.color.color)
            )
            Text(
                text = group.name,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TabGroupEditorDialog(
    title: String,
    initialName: String,
    initialColor: TabGroupColor,
    onDismiss: () -> Unit,
    onSave: (String, TabGroupColor) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var chosenColor by remember { mutableStateOf(initialColor) }
    val presetCategories = remember { listOf("Work", "Research", "Shopping", "Reading", "Social", "Travel") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Category Name") },
                    placeholder = { Text("e.g. Research, Work, Shopping") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("category_name_input")
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    presetCategories.forEach { preset ->
                        AssistChip(
                            onClick = { name = preset },
                            label = { Text(preset, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
                Text("Category Color", style = MaterialTheme.typography.labelMedium)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TabGroupColor.entries.forEach { preset ->
                        val selected = preset == chosenColor
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(preset.color)
                                .then(
                                    if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { chosenColor = preset }
                                .testTag("category_color_${preset.name.lowercase()}")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name.ifBlank { "Research" }, chosenColor) },
                modifier = Modifier.testTag("category_save_button")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
