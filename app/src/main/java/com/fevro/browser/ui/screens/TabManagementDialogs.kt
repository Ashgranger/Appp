package com.fevro.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Flight
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ShoppingBag
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.data.BrowserWorkspace
import com.fevro.browser.data.TabSleepTimeout
import com.fevro.browser.data.WorkspaceIcon
import com.fevro.browser.engine.TabMemorySaver
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.viewmodel.TabGroup
import com.fevro.browser.viewmodel.TabGroupColor
import com.fevro.browser.viewmodel.TabSession

internal fun workspaceIconVector(icon: WorkspaceIcon): ImageVector = when (icon) {
    WorkspaceIcon.PERSONAL -> Icons.Filled.Person
    WorkspaceIcon.WORK -> Icons.Filled.Work
    WorkspaceIcon.RESEARCH -> Icons.Filled.MenuBook
    WorkspaceIcon.DEV -> Icons.Filled.Code
    WorkspaceIcon.SHOPPING -> Icons.Filled.ShoppingBag
    WorkspaceIcon.MEDIA -> Icons.Filled.PlayCircle
    WorkspaceIcon.TRAVEL -> Icons.Filled.Flight
    WorkspaceIcon.STAR -> Icons.Filled.AutoAwesome
}

@Composable
internal fun SuspendedTabBadge(
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)),
        shadowElevation = if (compact) 0.dp else 2.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 6.dp else 8.dp,
                vertical = if (compact) 2.dp else 3.dp
            ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Bedtime,
                contentDescription = "Suspended tab",
                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(if (compact) 11.dp else 12.dp)
            )
            Text(
                text = if (compact) "Sleeping" else "Suspended",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                maxLines = 1
            )
        }
    }
}

@Composable
internal fun MemorySaverControlCard(
    liveTabCount: Int,
    suspendedTabCount: Int,
    suspendableCount: Int,
    memorySaverEnabled: Boolean,
    tabSleepTimeout: TabSleepTimeout,
    onSuspendIdleNow: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val savedMb = TabMemorySaver.estimateSavedMemoryMb(suspendedTabCount)
    val autoLabel = if (memorySaverEnabled && tabSleepTimeout != TabSleepTimeout.OFF) {
        "Auto · ${tabSleepTimeout.label}"
    } else {
        "Manual"
    }

    Surface(
        onClick = onOpenSettings,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(
            width = 0.85.dp,
            color = if (suspendedTabCount > 0) {
                ShieldEmerald.copy(alpha = 0.42f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            }
        ),
        modifier = modifier
            .fillMaxWidth()
            .testTag("memory_saver_control_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(
                        if (suspendedTabCount > 0) ShieldEmerald.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)
                    )
            ) {
                Icon(
                    imageVector = if (suspendedTabCount > 0) Icons.Filled.Bedtime else Icons.Filled.Memory,
                    contentDescription = "Memory Saver status",
                    tint = if (suspendedTabCount > 0) ShieldEmerald else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Memory Saver",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = autoLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = buildString {
                        append("$liveTabCount active")
                        if (suspendedTabCount > 0) {
                            append(" · $suspendedTabCount suspended (~$savedMb MB saved)")
                        } else if (suspendableCount > 0) {
                            append(" · $suspendableCount idle ready to suspend")
                        } else {
                            append(" · All background tabs optimized")
                        }
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (suspendedTabCount > 0) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (suspendableCount > 0) {
                Surface(
                    onClick = onSuspendIdleNow,
                    shape = RoundedCornerShape(50),
                    color = ShieldEmerald.copy(alpha = 0.16f),
                    border = BorderStroke(0.75.dp, ShieldEmerald.copy(alpha = 0.45f)),
                    modifier = Modifier.testTag("tab_hibernate_ram_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Bedtime,
                            contentDescription = "Suspend idle tabs",
                            tint = ShieldEmerald,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = "Suspend",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = ShieldEmerald
                        )
                    }
                }
            } else {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = "Configure Memory Saver",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
internal fun MemorySaverConfigDialog(
    liveTabCount: Int,
    suspendedTabCount: Int,
    suspendableCount: Int,
    otherWorkspaceSuspendableCount: Int = 0,
    memorySaverEnabled: Boolean,
    tabSleepTimeout: TabSleepTimeout,
    onUpdateConfig: (Boolean, TabSleepTimeout) -> Unit,
    onSuspendIdleNow: () -> Unit,
    onSuspendOtherWorkspaces: () -> Unit = {},
    onWakeAllSuspended: () -> Unit,
    onDismiss: () -> Unit
) {
    val savedMb = TabMemorySaver.estimateSavedMemoryMb(suspendedTabCount)
    var enabled by remember(memorySaverEnabled) { mutableStateOf(memorySaverEnabled) }
    var selectedTimeout by remember(tabSleepTimeout) {
        mutableStateOf(
            if (tabSleepTimeout == TabSleepTimeout.OFF) TabSleepTimeout.MIN_30 else tabSleepTimeout
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Memory,
                    contentDescription = null,
                    tint = ShieldEmerald
                )
                Text("Tab Memory Saver", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        MemoryStatPill(label = "Live RAM", value = "$liveTabCount")
                        MemoryStatPill(label = "Suspended", value = "$suspendedTabCount")
                        MemoryStatPill(label = "Est. Saved", value = "~${savedMb}MB", highlight = suspendedTabCount > 0)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-suspend idle tabs",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Frees WebView memory automatically after inactivity",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = enabled,
                        onCheckedChange = { next ->
                            enabled = next
                            onUpdateConfig(next, if (next) selectedTimeout else TabSleepTimeout.OFF)
                        },
                        modifier = Modifier.testTag("memory_saver_auto_switch")
                    )
                }

                if (enabled) {
                    Text(
                        text = "Suspend after inactivity",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(
                            TabSleepTimeout.MIN_15,
                            TabSleepTimeout.MIN_30,
                            TabSleepTimeout.HOUR_1
                        ).forEach { timeout ->
                            FilterChip(
                                selected = selectedTimeout == timeout,
                                onClick = {
                                    selectedTimeout = timeout
                                    onUpdateConfig(true, timeout)
                                },
                                label = { Text(timeout.label) },
                                modifier = Modifier.testTag("memory_saver_timeout_${timeout.name.lowercase()}")
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            onSuspendIdleNow()
                            onDismiss()
                        },
                        enabled = suspendableCount > 0,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("memory_saver_suspend_now_btn")
                    ) {
                        Icon(Icons.Filled.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Suspend ($suspendableCount)", maxLines = 1)
                    }
                    if (suspendedTabCount > 0) {
                        OutlinedButton(
                            onClick = {
                                onWakeAllSuspended()
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("memory_saver_wake_all_btn")
                        ) {
                            Icon(Icons.Filled.WbSunny, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Wake All", maxLines = 1)
                        }
                    }
                }

                if (otherWorkspaceSuspendableCount > 0) {
                    OutlinedButton(
                        onClick = {
                            onSuspendOtherWorkspaces()
                            onDismiss()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("memory_saver_suspend_other_spaces_btn")
                    ) {
                        Icon(Icons.Filled.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Suspend Other Workspaces ($otherWorkspaceSuspendableCount)", maxLines = 1)
                    }
                }

                Text(
                    text = "Active, pinned, split-screen, and media-playing tabs stay awake automatically.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Done") }
        }
    )
}

@Composable
private fun MemoryStatPill(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = if (highlight) ShieldEmerald else MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun WorkspaceEditorDialog(
    editingWorkspace: BrowserWorkspace?,
    onDismiss: () -> Unit,
    onSave: (
        name: String,
        color: TabGroupColor,
        icon: WorkspaceIcon,
        autoSuspendOnSwitch: Boolean,
        defaultHomeUrl: String
    ) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    val isEditing = editingWorkspace != null
    var name by remember(editingWorkspace) { mutableStateOf(editingWorkspace?.name ?: "") }
    var color by remember(editingWorkspace) { mutableStateOf(editingWorkspace?.color ?: TabGroupColor.EMERALD) }
    var icon by remember(editingWorkspace) { mutableStateOf(editingWorkspace?.icon ?: WorkspaceIcon.WORK) }
    var autoSuspendOnSwitch by remember(editingWorkspace) {
        mutableStateOf(editingWorkspace?.autoSuspendOnSwitch ?: false)
    }
    var defaultHomeUrl by remember(editingWorkspace) {
        mutableStateOf(editingWorkspace?.defaultHomeUrl ?: "")
    }
    var confirmDelete by remember { mutableStateOf(false) }

    val presets = remember {
        listOf(
            Triple("Work", WorkspaceIcon.WORK, TabGroupColor.COBALT),
            Triple("Research", WorkspaceIcon.RESEARCH, TabGroupColor.VIOLET),
            Triple("Dev", WorkspaceIcon.DEV, TabGroupColor.EMERALD),
            Triple("Shopping", WorkspaceIcon.SHOPPING, TabGroupColor.AMBER),
            Triple("Media", WorkspaceIcon.MEDIA, TabGroupColor.CRIMSON),
            Triple("Travel", WorkspaceIcon.TRAVEL, TabGroupColor.TEAL)
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isEditing) "Customize Workspace" else "New Workspace",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24) },
                    label = { Text("Workspace Name") },
                    placeholder = { Text("Work, Research, Dev…") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workspace_name_input")
                )

                if (!isEditing) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { (presetName, presetIcon, presetColor) ->
                            AssistChip(
                                onClick = {
                                    name = presetName
                                    icon = presetIcon
                                    color = presetColor
                                },
                                leadingIcon = {
                                    Icon(
                                        imageVector = workspaceIconVector(presetIcon),
                                        contentDescription = null,
                                        tint = presetColor.color,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                label = { Text(presetName, style = MaterialTheme.typography.labelSmall) }
                            )
                        }
                    }
                }

                Text(
                    text = "Icon",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                val iconRows = WorkspaceIcon.entries.chunked(4)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    iconRows.forEach { rowIcons ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            rowIcons.forEach { option ->
                                val selected = icon == option
                                Surface(
                                    onClick = { icon = option },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) color.color.copy(alpha = 0.18f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    border = BorderStroke(
                                        width = if (selected) 1.75.dp else 0.75.dp,
                                        color = if (selected) color.color else MaterialTheme.colorScheme.outlineVariant
                                    ),
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("workspace_icon_${option.name.lowercase()}")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = workspaceIconVector(option),
                                            contentDescription = option.label,
                                            tint = if (selected) color.color else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Accent Color",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TabGroupColor.entries.forEach { option ->
                        val selected = color == option
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(option.color)
                                .then(
                                    if (selected) Modifier.border(2.5.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                                .clickable { color = option }
                                .testTag("workspace_color_${option.name.lowercase()}")
                        ) {
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Filled.Check,
                                    contentDescription = option.label,
                                    tint = MaterialTheme.colorScheme.surface,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Auto-suspend on switch",
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "Suspend tabs here when switching to another space",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = autoSuspendOnSwitch,
                        onCheckedChange = { autoSuspendOnSwitch = it },
                        modifier = Modifier.testTag("workspace_auto_suspend_switch")
                    )
                }

                OutlinedTextField(
                    value = defaultHomeUrl,
                    onValueChange = { defaultHomeUrl = it.take(160) },
                    label = { Text("Default Homepage (optional)") },
                    placeholder = { Text("e.g. github.com, docs.google.com") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workspace_default_url_input")
                )

                if (isEditing && editingWorkspace?.isDefault == false && onDelete != null) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    if (!confirmDelete) {
                        OutlinedButton(
                            onClick = { confirmDelete = true },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("workspace_delete_request")
                        ) {
                            Icon(Icons.Filled.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Delete Workspace")
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Tabs and groups in \"${editingWorkspace.name}\" will be safely moved to Personal.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = { confirmDelete = false },
                                        modifier = Modifier.weight(1f)
                                    ) { Text("Keep") }
                                    Button(
                                        onClick = {
                                            onDelete()
                                            onDismiss()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("workspace_delete_confirm")
                                    ) { Text("Delete") }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalName = name.trim().ifEmpty { editingWorkspace?.name ?: "" }
                    if (finalName.isNotEmpty()) {
                        onSave(finalName, color, icon, autoSuspendOnSwitch, defaultHomeUrl)
                        onDismiss()
                    }
                },
                enabled = name.isNotBlank() || isEditing,
                modifier = Modifier.testTag("workspace_create_confirm")
            ) {
                Text(if (isEditing) "Save" else "Create")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun TabQuickOrganizeDialog(
    tab: TabSession,
    isActiveTab: Boolean,
    segmentGroups: List<TabGroup>,
    workspaces: List<BrowserWorkspace>,
    onTogglePin: () -> Unit,
    onDuplicate: () -> Unit,
    onToggleMute: () -> Unit,
    onSuspendTab: () -> Unit,
    onWakeTab: () -> Unit,
    onMoveToWorkspace: (String) -> Unit,
    onAssignToGroup: (String?) -> Unit,
    onCreateNewGroup: () -> Unit,
    onDismiss: () -> Unit
) {
    val canSuspend = !isActiveTab && !tab.isPinned && !tab.isStartPage && !tab.isSleeping

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Organize Tab", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = tab.title.ifBlank { tab.displayHost },
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = tab.displayHost,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        if (tab.isSleeping) {
                            SuspendedTabBadge(compact = true)
                        }
                    }
                }

                // Quick actions row 1: Pin & Suspend/Wake
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onTogglePin()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_toggle_pin_tab_${tab.id}")
                    ) {
                        Icon(Icons.Filled.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(if (tab.isPinned) "Unpin" else "Pin", maxLines = 1)
                    }

                    if (tab.isSleeping) {
                        Button(
                            onClick = {
                                onWakeTab()
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_wake_tab_${tab.id}")
                        ) {
                            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Wake", maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = {
                                onSuspendTab()
                                onDismiss()
                            },
                            enabled = canSuspend,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_suspend_tab_${tab.id}")
                        ) {
                            Icon(Icons.Filled.Bedtime, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Suspend", maxLines = 1)
                        }
                    }
                }

                // Quick actions row 2: Duplicate & Mute
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            onDuplicate()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dialog_duplicate_tab_${tab.id}")
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Duplicate", maxLines = 1)
                    }
                    if (!tab.isStartPage) {
                        OutlinedButton(
                            onClick = {
                                onToggleMute()
                                onDismiss()
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dialog_toggle_mute_tab_${tab.id}")
                        ) {
                            Icon(
                                imageVector = if (tab.isMuted) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (tab.isMuted) "Unmute" else "Mute", maxLines = 1)
                        }
                    }
                }

                // Move to Workspace section (Normal tabs when multiple workspaces exist)
                if (!tab.isIncognito && workspaces.size > 1) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    Text(
                        text = "Workspace",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        workspaces.forEach { ws ->
                            val isCurrent = tab.workspaceId == ws.id
                            Surface(
                                onClick = {
                                    if (!isCurrent) onMoveToWorkspace(ws.id)
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(50),
                                color = if (isCurrent) ws.color.color.copy(alpha = 0.2f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                border = BorderStroke(
                                    width = if (isCurrent) 1.5.dp else 0.75.dp,
                                    color = if (isCurrent) ws.color.color else MaterialTheme.colorScheme.outlineVariant
                                ),
                                modifier = Modifier.testTag("dialog_move_workspace_${ws.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = workspaceIconVector(ws.icon),
                                        contentDescription = null,
                                        tint = ws.color.color,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = ws.name,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                        ),
                                        color = if (isCurrent) ws.color.color else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }
                }

                // Tab Group / Category section
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Text(
                    text = "Tab Group",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    onClick = {
                        onAssignToGroup(null)
                        onDismiss()
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = if (tab.groupId == null) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                    else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(text = "Ungrouped", style = MaterialTheme.typography.bodyMedium)
                        if (tab.groupId == null) {
                            Text("Current", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
                segmentGroups.forEach { group ->
                    val isMember = tab.groupId == group.id
                    Surface(
                        onClick = {
                            onAssignToGroup(group.id)
                            onDismiss()
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = group.color.color.copy(alpha = if (isMember) 0.24f else 0.13f),
                        border = if (isMember) BorderStroke(1.5.dp, group.color.color) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(group.color.color)
                            )
                            Text(
                                text = group.name,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (isMember) FontWeight.Bold else FontWeight.Medium
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            if (isMember) {
                                Text("Current", style = MaterialTheme.typography.labelSmall, color = group.color.color)
                            }
                        }
                    }
                }
                TextButton(
                    onClick = {
                        onDismiss()
                        onCreateNewGroup()
                    },
                    modifier = Modifier.testTag("dialog_create_new_category_button")
                ) {
                    Icon(Icons.Filled.CreateNewFolder, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Create New Group")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
internal fun MoveToWorkspaceDialog(
    title: String,
    subtitle: String,
    workspaces: List<BrowserWorkspace>,
    currentWorkspaceId: String,
    onSelectWorkspace: (String) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                workspaces.forEach { ws ->
                    val isCurrent = ws.id == currentWorkspaceId
                    Surface(
                        onClick = {
                            if (!isCurrent) onSelectWorkspace(ws.id)
                            onDismiss()
                        },
                        enabled = !isCurrent,
                        shape = RoundedCornerShape(12.dp),
                        color = if (isCurrent) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        else ws.color.color.copy(alpha = 0.13f),
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (isCurrent) MaterialTheme.colorScheme.outlineVariant
                            else ws.color.color.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("move_target_workspace_${ws.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = workspaceIconVector(ws.icon),
                                contentDescription = null,
                                tint = if (isCurrent) MaterialTheme.colorScheme.onSurfaceVariant else ws.color.color,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = ws.name,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = if (isCurrent) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            if (isCurrent) {
                                Text(
                                    text = "Current",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
