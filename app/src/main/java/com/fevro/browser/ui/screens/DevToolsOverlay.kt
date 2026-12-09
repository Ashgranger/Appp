package com.fevro.browser.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fevro.browser.engine.DevNetworkClassifier
import com.fevro.browser.engine.DevNetworkEntry
import com.fevro.browser.engine.DevNetworkOutcome
import com.fevro.browser.engine.DevNetworkResourceType
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.ui.theme.WarningAmber
import com.fevro.browser.viewmodel.DevConsoleEntry
import com.fevro.browser.viewmodel.DevConsoleLevel
import com.fevro.browser.viewmodel.DevPageDiagnostics
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DevToolsTab(val label: String) {
    CONSOLE("Console"),
    NETWORK("Network"),
    PAGE("Perf"),
    STORAGE("Storage")
}

private enum class NetworkFilterMode(val label: String) {
    ALL("All"),
    BLOCKED("Blocked"),
    THIRD_PARTY("3rd-Party"),
    SCRIPTS("JS/CSS"),
    XHR("XHR"),
    MEDIA("Img/Media")
}

private val QUICK_SNIPPETS = listOf(
    "document.title" to "Title",
    "location.href" to "URL",
    "navigator.userAgent" to "UA",
    "document.querySelectorAll('*').length" to "DOM #",
    "window.innerWidth + 'x' + window.innerHeight" to "Viewport",
    "Math.round(performance.now()) + ' ms'" to "Uptime"
)

@Composable
fun DevToolsOverlay(
    url: String,
    consoleEntries: List<DevConsoleEntry>,
    networkEntries: List<DevNetworkEntry> = emptyList(),
    diagnostics: DevPageDiagnostics?,
    isLoadingDiagnostics: Boolean,
    onEvaluateJs: (String) -> Unit,
    onClearConsole: () -> Unit,
    onClearNetwork: () -> Unit = {},
    onBlockNetworkHost: (String) -> Unit = {},
    onSetLocalStorageItem: (String, String) -> Unit = { _, _ -> },
    onRemoveStorageItem: (area: String, key: String) -> Unit = { _, _ -> },
    onClearOriginWebStorage: () -> Unit = {},
    onRefreshDiagnostics: () -> Unit,
    onOpenViewSource: () -> Unit,
    onCopiedMessage: (String) -> Unit,
    onClose: () -> Unit
) {
    var activeTab by remember { mutableStateOf(DevToolsTab.CONSOLE) }
    var jsInput by remember { mutableStateOf("") }
    var levelFilter by remember { mutableStateOf<DevConsoleLevel?>(null) }
    var networkFilter by remember { mutableStateOf(NetworkFilterMode.ALL) }
    var networkQuery by remember { mutableStateOf("") }
    var showAddLocalStorageDialog by remember { mutableStateOf(false) }
    var newStorageKey by remember { mutableStateOf("") }
    var newStorageValue by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    val timeFmt = remember { SimpleDateFormat("HH:mm:ss", Locale.US) }

    val filteredConsole = remember(consoleEntries, levelFilter) {
        if (levelFilter == null) consoleEntries
        else consoleEntries.filter { it.level == levelFilter }
    }

    val filteredNetwork = remember(networkEntries, networkFilter, networkQuery) {
        val q = networkQuery.trim().lowercase()
        networkEntries.filter { entry ->
            val modeOk = when (networkFilter) {
                NetworkFilterMode.ALL -> true
                NetworkFilterMode.BLOCKED -> entry.outcome != DevNetworkOutcome.ALLOWED
                NetworkFilterMode.THIRD_PARTY -> entry.isThirdParty
                NetworkFilterMode.SCRIPTS -> entry.resourceType == DevNetworkResourceType.SCRIPT || entry.resourceType == DevNetworkResourceType.STYLESHEET
                NetworkFilterMode.XHR -> entry.resourceType == DevNetworkResourceType.XHR
                NetworkFilterMode.MEDIA -> entry.resourceType == DevNetworkResourceType.IMAGE || entry.resourceType == DevNetworkResourceType.MEDIA
            }
            val queryOk = q.isEmpty() ||
                entry.host.lowercase().contains(q) ||
                entry.path.lowercase().contains(q)
            modeOk && queryOk
        }
    }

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
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("devtools_close_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Close Developer Tools")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Developer Tools",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1
                            )
                            Text(
                                text = url.ifBlank { "No active page" },
                                style = MonoCodeStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = onOpenViewSource,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("devtools_view_source_button")
                        ) {
                            Icon(
                                Icons.Filled.Code,
                                contentDescription = "View HTML source",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onRefreshDiagnostics,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("devtools_refresh_button")
                        ) {
                            Icon(
                                Icons.Filled.Refresh,
                                contentDescription = "Refresh page inspection",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DevToolsTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            val icon = when (tab) {
                                DevToolsTab.CONSOLE -> Icons.Filled.Terminal
                                DevToolsTab.NETWORK -> Icons.Filled.Public
                                DevToolsTab.PAGE -> Icons.Filled.Speed
                                DevToolsTab.STORAGE -> Icons.Filled.Storage
                            }
                            val tabLabel = when (tab) {
                                DevToolsTab.CONSOLE -> if (consoleEntries.isNotEmpty()) "${tab.label} (${consoleEntries.size})" else tab.label
                                DevToolsTab.NETWORK -> if (networkEntries.isNotEmpty()) "${tab.label} (${networkEntries.size})" else tab.label
                                else -> tab.label
                            }
                            Surface(
                                onClick = {
                                    activeTab = tab
                                    if ((tab == DevToolsTab.PAGE || tab == DevToolsTab.STORAGE) && diagnostics == null && !isLoadingDiagnostics) {
                                        onRefreshDiagnostics()
                                    }
                                },
                                shape = RoundedCornerShape(50),
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("devtools_tab_${tab.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.Center
                                ) {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        tint = if (selected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = tabLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 800.dp)
            ) {
                when (activeTab) {
                    DevToolsTab.CONSOLE -> {
                        // Filter bar + clear
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilterChip(
                                selected = levelFilter == null,
                                onClick = { levelFilter = null },
                                label = { Text("All (${consoleEntries.size})") },
                                modifier = Modifier.testTag("devtools_filter_all")
                            )
                            val errorCount = consoleEntries.count { it.level == DevConsoleLevel.ERROR }
                            val warnCount = consoleEntries.count { it.level == DevConsoleLevel.WARN }
                            FilterChip(
                                selected = levelFilter == DevConsoleLevel.ERROR,
                                onClick = { levelFilter = if (levelFilter == DevConsoleLevel.ERROR) null else DevConsoleLevel.ERROR },
                                label = { Text("Errors ($errorCount)") },
                                modifier = Modifier.testTag("devtools_filter_error")
                            )
                            FilterChip(
                                selected = levelFilter == DevConsoleLevel.WARN,
                                onClick = { levelFilter = if (levelFilter == DevConsoleLevel.WARN) null else DevConsoleLevel.WARN },
                                label = { Text("Warns ($warnCount)") },
                                modifier = Modifier.testTag("devtools_filter_warn")
                            )
                            FilterChip(
                                selected = levelFilter == DevConsoleLevel.RESULT,
                                onClick = { levelFilter = if (levelFilter == DevConsoleLevel.RESULT) null else DevConsoleLevel.RESULT },
                                label = { Text("REPL") },
                                modifier = Modifier.testTag("devtools_filter_result")
                            )
                            if (consoleEntries.isNotEmpty()) {
                                IconButton(
                                    onClick = onClearConsole,
                                    modifier = Modifier.testTag("devtools_clear_console")
                                ) {
                                    Icon(
                                        Icons.Filled.DeleteSweep,
                                        contentDescription = "Clear console logs",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Console output feed
                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .testTag("devtools_console_list"),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (filteredConsole.isEmpty()) {
                                item(key = "console_empty") {
                                    Surface(
                                        shape = RoundedCornerShape(16.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(20.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = "JavaScript Console Ready",
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                            Text(
                                                text = "Page console.log, warnings, errors, and your live JS evaluations appear here. Tap a quick snippet below or type any expression.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            } else {
                                items(filteredConsole, key = { it.id }) { entry ->
                                    val (accent, badge) = when (entry.level) {
                                        DevConsoleLevel.ERROR -> MaterialTheme.colorScheme.error to "ERR"
                                        DevConsoleLevel.WARN -> WarningAmber to "WARN"
                                        DevConsoleLevel.RESULT -> ShieldEmerald to "OUT"
                                        DevConsoleLevel.INFO -> MaterialTheme.colorScheme.primary to "INFO"
                                        DevConsoleLevel.LOG -> MaterialTheme.colorScheme.onSurfaceVariant to "LOG"
                                    }
                                    Surface(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(entry.message))
                                            onCopiedMessage("Copied console output")
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        color = accent.copy(alpha = 0.08f),
                                        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.25f)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = badge,
                                                    style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                                                    color = accent
                                                )
                                                val meta = buildString {
                                                    if (entry.source.isNotBlank()) {
                                                        append(entry.source.substringAfterLast('/').take(28))
                                                        if (entry.lineNumber > 0) append(":${entry.lineNumber}")
                                                        append(" • ")
                                                    }
                                                    append(timeFmt.format(Date(entry.timestampMs)))
                                                }
                                                Text(
                                                    text = meta,
                                                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Text(
                                                text = entry.message,
                                                style = MonoCodeStyle.copy(fontSize = 12.sp),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Quick JS snippets row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QUICK_SNIPPETS.forEach { (expr, label) ->
                                Surface(
                                    onClick = { onEvaluateJs(expr) },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Text(
                                        text = label,
                                        style = MonoCodeStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        // Live JS REPL input bar
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface)
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = jsInput,
                                onValueChange = { jsInput = it },
                                placeholder = { Text("Run JavaScript expression...", style = MonoCodeStyle) },
                                textStyle = MonoCodeStyle,
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                keyboardActions = KeyboardActions(
                                    onSend = {
                                        val code = jsInput.trim()
                                        if (code.isNotEmpty()) {
                                            onEvaluateJs(code)
                                            jsInput = ""
                                        }
                                    }
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("devtools_js_input")
                            )
                            FilledIconButton(
                                onClick = {
                                    val code = jsInput.trim()
                                    if (code.isNotEmpty()) {
                                        onEvaluateJs(code)
                                        jsInput = ""
                                    }
                                },
                                enabled = jsInput.isNotBlank(),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("devtools_js_run_button")
                            ) {
                                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Evaluate JavaScript")
                            }
                        }
                    }

                    DevToolsTab.PAGE -> {
                        if (isLoadingDiagnostics) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else if (diagnostics == null) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Tap Refresh to inspect page metrics", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    DevMetricSectionCard(
                                        title = "DOM Breakdown",
                                        rows = listOf(
                                            "Total DOM Nodes" to "${diagnostics.domNodeCount}",
                                            "Scripts" to "${diagnostics.scriptCount}",
                                            "Stylesheets" to "${diagnostics.stylesheetCount}",
                                            "Images" to "${diagnostics.imageCount}",
                                            "Links" to "${diagnostics.linkCount}",
                                            "Iframes" to "${diagnostics.iframeCount}"
                                        )
                                    )
                                }
                                item {
                                    DevMetricSectionCard(
                                        title = "Navigation Timing",
                                        rows = listOf(
                                            "DNS Lookup" to "${diagnostics.dnsMs} ms",
                                            "TCP Connect" to "${diagnostics.tcpMs} ms",
                                            "Time to First Byte (TTFB)" to "${diagnostics.ttfbMs} ms",
                                            "DOM Interactive" to "${diagnostics.domInteractiveMs} ms",
                                            "Full Load Complete" to "${diagnostics.loadCompleteMs} ms"
                                        )
                                    )
                                }
                                item {
                                    DevMetricSectionCard(
                                        title = "Document & Viewport",
                                        rows = listOf(
                                            "Ready State" to diagnostics.readyState.ifBlank { "unknown" },
                                            "Charset" to diagnostics.charset.ifBlank { "UTF-8" },
                                            "Viewport" to "${diagnostics.viewportWidth} x ${diagnostics.viewportHeight} (@${diagnostics.devicePixelRatio}x)",
                                            "User-Agent" to diagnostics.userAgent
                                        )
                                    )
                                }
                            }
                        }
                    }

                    DevToolsTab.NETWORK -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = networkQuery,
                                    onValueChange = { networkQuery = it },
                                    placeholder = { Text("Filter host or path…", style = MaterialTheme.typography.bodySmall) },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("devtools_network_search")
                                )
                                IconButton(
                                    onClick = onClearNetwork,
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("devtools_network_clear")
                                ) {
                                    Icon(Icons.Filled.DeleteSweep, contentDescription = "Clear network log")
                                }
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 14.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                NetworkFilterMode.entries.forEach { mode ->
                                    val count = when (mode) {
                                        NetworkFilterMode.ALL -> networkEntries.size
                                        NetworkFilterMode.BLOCKED -> networkEntries.count { it.outcome != DevNetworkOutcome.ALLOWED }
                                        NetworkFilterMode.THIRD_PARTY -> networkEntries.count { it.isThirdParty }
                                        else -> null
                                    }
                                    FilterChip(
                                        selected = networkFilter == mode,
                                        onClick = { networkFilter = mode },
                                        label = { Text(if (count != null) "${mode.label} ($count)" else mode.label) }
                                    )
                                }
                            }
                            if (filteredNetwork.isEmpty()) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = if (networkEntries.isEmpty()) "Reload page to inspect live requests" else "No matching requests",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(filteredNetwork, key = { it.id }) { entry ->
                                        DevNetworkEntryCard(
                                            entry = entry,
                                            timeLabel = timeFmt.format(Date(entry.timestampMs)),
                                            onCopyUrl = {
                                                clipboard.setText(AnnotatedString(entry.url))
                                                onCopiedMessage("URL copied")
                                            },
                                            onCopyCurl = {
                                                clipboard.setText(AnnotatedString(DevNetworkClassifier.buildCurlCommand(entry)))
                                                onCopiedMessage("cURL copied")
                                            },
                                            onBlockHost = { onBlockNetworkHost(entry.host) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    DevToolsTab.STORAGE -> {
                        if (isLoadingDiagnostics) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        } else if (diagnostics == null) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                Text("Tap Refresh to inspect site storage", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                item {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedButton(
                                            onClick = { showAddLocalStorageDialog = true },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("devtools_add_storage")
                                        ) {
                                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Set LocalStorage")
                                        }
                                        OutlinedButton(
                                            onClick = onClearOriginWebStorage,
                                            modifier = Modifier.testTag("devtools_clear_storage")
                                        ) {
                                            Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Clear")
                                        }
                                    }
                                }
                                item {
                                    DevStorageSectionCard(
                                        title = "LocalStorage (${diagnostics.localStorageEntries.size})",
                                        entries = diagnostics.localStorageEntries,
                                        emptyText = "Empty",
                                        onCopy = { k, v ->
                                            clipboard.setText(AnnotatedString("$k=$v"))
                                            onCopiedMessage("Copied $k")
                                        },
                                        onDelete = { k -> onRemoveStorageItem("local", k) }
                                    )
                                }
                                item {
                                    DevStorageSectionCard(
                                        title = "SessionStorage (${diagnostics.sessionStorageEntries.size})",
                                        entries = diagnostics.sessionStorageEntries,
                                        emptyText = "Empty",
                                        onCopy = { k, v ->
                                            clipboard.setText(AnnotatedString("$k=$v"))
                                            onCopiedMessage("Copied $k")
                                        },
                                        onDelete = { k -> onRemoveStorageItem("session", k) }
                                    )
                                }
                                item {
                                    DevStorageSectionCard(
                                        title = "Document Cookies (${diagnostics.cookies.size})",
                                        entries = diagnostics.cookies,
                                        emptyText = "No JS-accessible cookies",
                                        onCopy = { k, v ->
                                            clipboard.setText(AnnotatedString("$k=$v"))
                                            onCopiedMessage("Copied cookie $k")
                                        },
                                        onDelete = { k -> onRemoveStorageItem("cookie", k) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddLocalStorageDialog) {
        AlertDialog(
            onDismissRequest = { showAddLocalStorageDialog = false },
            title = { Text("Set localStorage Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newStorageKey,
                        onValueChange = { newStorageKey = it },
                        label = { Text("Key") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newStorageValue,
                        onValueChange = { newStorageValue = it },
                        label = { Text("Value") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val k = newStorageKey.trim()
                        if (k.isNotEmpty()) {
                            onSetLocalStorageItem(k, newStorageValue)
                            newStorageKey = ""
                            newStorageValue = ""
                            showAddLocalStorageDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddLocalStorageDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DevNetworkEntryCard(
    entry: DevNetworkEntry,
    timeLabel: String,
    onCopyUrl: () -> Unit,
    onCopyCurl: () -> Unit,
    onBlockHost: () -> Unit
) {
    val isBlocked = entry.outcome != DevNetworkOutcome.ALLOWED
    val accent = when {
        isBlocked -> MaterialTheme.colorScheme.error
        entry.isThirdParty -> WarningAmber
        else -> ShieldEmerald
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isBlocked) MaterialTheme.colorScheme.error.copy(alpha = 0.4f) else MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = accent.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (isBlocked) "BLOCKED" else entry.resourceType.label,
                        style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                        color = accent,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Text(
                    text = entry.method,
                    style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (entry.isThirdParty) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = WarningAmber.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "3P",
                            style = MonoCodeStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
                            color = WarningAmber,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Text(
                    text = timeLabel,
                    style = MonoCodeStyle.copy(fontSize = 10.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = entry.host,
                style = MonoCodeStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = entry.path,
                style = MonoCodeStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onCopyUrl) {
                    Text("URL", style = MaterialTheme.typography.labelSmall)
                }
                TextButton(onClick = onCopyCurl) {
                    Text("cURL", style = MaterialTheme.typography.labelSmall)
                }
                if (!isBlocked && entry.host.isNotBlank()) {
                    TextButton(onClick = onBlockHost) {
                        Icon(
                            Icons.Filled.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Block Host", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

@Composable
private fun DevMetricSectionCard(
    title: String,
    rows: List<Pair<String, String>>
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            rows.forEachIndexed { idx, (label, value) ->
                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = value,
                        style = MonoCodeStyle.copy(fontSize = 12.sp),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun DevStorageSectionCard(
    title: String,
    entries: List<Pair<String, String>>,
    emptyText: String,
    onCopy: (String, String) -> Unit,
    onDelete: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary
            )
            if (entries.isEmpty()) {
                Text(
                    text = emptyText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                entries.forEachIndexed { idx, (key, value) ->
                    if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = key,
                                style = MonoCodeStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = value,
                                style = MonoCodeStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onCopy(key, value) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "Copy $key",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDelete(key) },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Delete $key",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
