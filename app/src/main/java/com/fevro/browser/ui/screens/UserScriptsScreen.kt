package com.fevro.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.data.UserScriptRule
import com.fevro.browser.data.UserScriptType
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald

@Composable
fun UserScriptsScreen(
    rules: List<UserScriptRule>,
    activeHost: String?,
    onToggleRule: (String) -> Unit,
    onSaveRule: (existingId: String?, name: String, hostPattern: String, type: UserScriptType, code: String) -> Unit,
    onDeleteRule: (String) -> Unit,
    onClose: () -> Unit
) {
    var filterType by remember { mutableStateOf<UserScriptType?>(null) }
    var editingRule by remember { mutableStateOf<UserScriptRule?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }

    val filtered = remember(rules, filterType) {
        if (filterType == null) rules else rules.filter { it.type == filterType }
    }
    val activeCount = remember(rules) { rules.count { it.enabled } }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("userscripts_back_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Userscripts & CSS",
                                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "$activeCount active",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (activeCount > 0) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = filterType == null,
                            onClick = { filterType = null },
                            label = { Text("All (${rules.size})") },
                            modifier = Modifier.testTag("userscripts_filter_all")
                        )
                        FilterChip(
                            selected = filterType == UserScriptType.CSS,
                            onClick = { filterType = UserScriptType.CSS },
                            label = { Text("CSS") },
                            modifier = Modifier.testTag("userscripts_filter_css")
                        )
                        FilterChip(
                            selected = filterType == UserScriptType.JS,
                            onClick = { filterType = UserScriptType.JS },
                            label = { Text("JS") },
                            modifier = Modifier.testTag("userscripts_filter_js")
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreateDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .navigationBarsPadding()
                    .testTag("userscripts_add_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "Add rule")
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            items(filtered, key = { it.id }) { rule ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (rule.enabled) 1.dp else 0.75.dp,
                        color = if (rule.enabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 640.dp)
                        .testTag("userscript_card_${rule.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (rule.type == UserScriptType.CSS) {
                                        MaterialTheme.colorScheme.secondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.primaryContainer
                                    }
                                ) {
                                    Text(
                                        text = rule.type.name,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (rule.type == UserScriptType.CSS) {
                                            MaterialTheme.colorScheme.onSecondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        },
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Text(
                                    text = rule.name,
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = rule.hostPattern,
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (!rule.isBuiltIn) {
                            IconButton(
                                onClick = { editingRule = rule },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("userscript_edit_${rule.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Edit,
                                    contentDescription = "Edit rule",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = { onDeleteRule(rule.id) },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("userscript_delete_${rule.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Delete,
                                    contentDescription = "Delete rule",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        Switch(
                            checked = rule.enabled,
                            onCheckedChange = { onToggleRule(rule.id) },
                            modifier = Modifier.testTag("userscript_switch_${rule.id}")
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog || editingRule != null) {
        val current = editingRule
        var name by remember(current) { mutableStateOf(current?.name.orEmpty()) }
        var hostPattern by remember(current, activeHost) {
            mutableStateOf(current?.hostPattern ?: activeHost?.takeIf { it.isNotBlank() } ?: "*")
        }
        var type by remember(current) { mutableStateOf(current?.type ?: UserScriptType.CSS) }
        var code by remember(current) { mutableStateOf(current?.code.orEmpty()) }

        AlertDialog(
            onDismissRequest = {
                showCreateDialog = false
                editingRule = null
            },
            icon = { Icon(Icons.Filled.Code, contentDescription = null) },
            title = { Text(if (current == null) "New Rule" else "Edit Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UserScriptType.entries.forEach { t ->
                            FilterChip(
                                selected = type == t,
                                onClick = { type = t },
                                label = { Text(t.label) },
                                modifier = Modifier.testTag("userscript_type_${t.name.lowercase()}")
                            )
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(80) },
                        label = { Text("Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("userscript_name_input")
                    )
                    OutlinedTextField(
                        value = hostPattern,
                        onValueChange = { hostPattern = it.take(200) },
                        label = { Text("Host (* or domain.com)") },
                        singleLine = true,
                        textStyle = MonoCodeStyle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("userscript_host_input")
                    )
                    OutlinedTextField(
                        value = code,
                        onValueChange = { code = it },
                        label = { Text(if (type == UserScriptType.CSS) "CSS" else "JavaScript") },
                        placeholder = {
                            Text(
                                if (type == UserScriptType.CSS) "body { font-size: 18px !important; }"
                                else "document.title = 'Custom';"
                            )
                        },
                        minLines = 4,
                        maxLines = 8,
                        textStyle = MonoCodeStyle,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("userscript_code_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSaveRule(current?.id, name, hostPattern, type, code)
                        showCreateDialog = false
                        editingRule = null
                    },
                    enabled = name.isNotBlank() && code.isNotBlank(),
                    modifier = Modifier.testTag("userscript_save_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreateDialog = false
                        editingRule = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}
