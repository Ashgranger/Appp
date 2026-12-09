package com.fevro.browser.ui.components

import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.viewmodel.TabSession

/**
 * Adaptive Dual-WebView Split Screen viewport.
 * Automatically renders side-by-side on medium/expanded/landscape widths (>= 640dp)
 * and stacked top/bottom on compact portrait phones, with a draggable divider,
 * active-pane focus switching, tab picker, swap, and 1-tap exit.
 */
@Composable
fun SplitScreenViewport(
    primaryTab: TabSession,
    secondaryTab: TabSession,
    activeTabId: String,
    splitRatio: Float,
    availableTabs: List<TabSession>,
    getWebView: (TabSession) -> WebView,
    onSplitRatioChange: (Float) -> Unit,
    onFocusTab: (String) -> Unit,
    onSwapPanes: () -> Unit,
    onPickSecondaryTab: (String) -> Unit,
    onOpenNewSecondaryTab: () -> Unit,
    onNavigateTabBack: (String) -> Unit,
    onReloadTab: (String) -> Unit,
    onOpenOmniboxForTab: (String) -> Unit,
    onCloseSplit: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showTabPicker by remember { mutableStateOf(false) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isSideBySide = maxWidth >= 640.dp
        val density = LocalDensity.current
        val totalSpanPx = with(density) { (if (isSideBySide) maxWidth else maxHeight).toPx().coerceAtLeast(1f) }
        val clampedRatio = splitRatio.coerceIn(0.25f, 0.75f)

        if (isSideBySide) {
            Row(modifier = Modifier.fillMaxSize()) {
                SplitPaneHost(
                    tab = primaryTab,
                    isFocused = primaryTab.id == activeTabId,
                    isSecondary = false,
                    getWebView = getWebView,
                    onFocus = { onFocusTab(primaryTab.id) },
                    onTapUrl = { onOpenOmniboxForTab(primaryTab.id) },
                    onBack = { onNavigateTabBack(primaryTab.id) },
                    onReload = { onReloadTab(primaryTab.id) },
                    onSwap = onSwapPanes,
                    onPickTab = null,
                    onClose = null,
                    modifier = Modifier
                        .weight(clampedRatio)
                        .fillMaxHeight()
                )
                SplitDragDivider(
                    isVerticalBar = true,
                    onDragDeltaPx = { dx ->
                        onSplitRatioChange((clampedRatio + dx / totalSpanPx).coerceIn(0.25f, 0.75f))
                    },
                    onDoubleAction = onSwapPanes
                )
                SplitPaneHost(
                    tab = secondaryTab,
                    isFocused = secondaryTab.id == activeTabId,
                    isSecondary = true,
                    getWebView = getWebView,
                    onFocus = { onFocusTab(secondaryTab.id) },
                    onTapUrl = { onOpenOmniboxForTab(secondaryTab.id) },
                    onBack = { onNavigateTabBack(secondaryTab.id) },
                    onReload = { onReloadTab(secondaryTab.id) },
                    onSwap = onSwapPanes,
                    onPickTab = { showTabPicker = true },
                    onClose = onCloseSplit,
                    modifier = Modifier
                        .weight(1f - clampedRatio)
                        .fillMaxHeight()
                )
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                SplitPaneHost(
                    tab = primaryTab,
                    isFocused = primaryTab.id == activeTabId,
                    isSecondary = false,
                    getWebView = getWebView,
                    onFocus = { onFocusTab(primaryTab.id) },
                    onTapUrl = { onOpenOmniboxForTab(primaryTab.id) },
                    onBack = { onNavigateTabBack(primaryTab.id) },
                    onReload = { onReloadTab(primaryTab.id) },
                    onSwap = onSwapPanes,
                    onPickTab = null,
                    onClose = null,
                    modifier = Modifier
                        .weight(clampedRatio)
                        .fillMaxWidth()
                )
                SplitDragDivider(
                    isVerticalBar = false,
                    onDragDeltaPx = { dy ->
                        onSplitRatioChange((clampedRatio + dy / totalSpanPx).coerceIn(0.25f, 0.75f))
                    },
                    onDoubleAction = onSwapPanes
                )
                SplitPaneHost(
                    tab = secondaryTab,
                    isFocused = secondaryTab.id == activeTabId,
                    isSecondary = true,
                    getWebView = getWebView,
                    onFocus = { onFocusTab(secondaryTab.id) },
                    onTapUrl = { onOpenOmniboxForTab(secondaryTab.id) },
                    onBack = { onNavigateTabBack(secondaryTab.id) },
                    onReload = { onReloadTab(secondaryTab.id) },
                    onSwap = onSwapPanes,
                    onPickTab = { showTabPicker = true },
                    onClose = onCloseSplit,
                    modifier = Modifier
                        .weight(1f - clampedRatio)
                        .fillMaxWidth()
                )
            }
        }
    }

    if (showTabPicker) {
        AlertDialog(
            onDismissRequest = { showTabPicker = false },
            title = { Text("Second Pane Tab") },
            text = {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showTabPicker = false
                                    onOpenNewSecondaryTab()
                                }
                                .testTag("split_pick_new_tab")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = "New Tab in Split",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                    val candidates = availableTabs.filter { it.id != primaryTab.id && !it.isArchived }
                    items(candidates, key = { it.id }) { candidate ->
                        val isSelected = candidate.id == secondaryTab.id
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    showTabPicker = false
                                    onPickSecondaryTab(candidate.id)
                                }
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                                Text(
                                    text = candidate.title.ifBlank { candidate.displayHost },
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = candidate.displayHost,
                                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showTabPicker = false }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun SplitPaneHost(
    tab: TabSession,
    isFocused: Boolean,
    isSecondary: Boolean,
    getWebView: (TabSession) -> WebView,
    onFocus: () -> Unit,
    onTapUrl: () -> Unit,
    onBack: () -> Unit,
    onReload: () -> Unit,
    onSwap: () -> Unit,
    onPickTab: (() -> Unit)?,
    onClose: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val borderColor = if (isFocused) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }

    Column(modifier = modifier) {
        // Compact Pane Control Strip
        Surface(
            color = if (isFocused) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f)
            } else {
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            },
            border = BorderStroke(if (isFocused) 1.dp else 0.5.dp, borderColor),
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clickable(onClick = onFocus)
                .testTag(if (isSecondary) "split_pane_secondary_header" else "split_pane_primary_header")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(if (isFocused) MaterialTheme.colorScheme.primary else Color.Transparent)
                )
                if (tab.canGoBack) {
                    IconButton(onClick = onBack, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(15.dp))
                    }
                }
                Icon(
                    imageVector = if (tab.isSecure) Icons.Filled.Lock else Icons.Filled.Public,
                    contentDescription = null,
                    tint = if (tab.isSecure) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(13.dp)
                )
                Text(
                    text = if (tab.isStartPage) "Tap to browse…" else tab.displayHost,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .clickable {
                            onFocus()
                            onTapUrl()
                        }
                )
                if (!tab.isStartPage) {
                    IconButton(onClick = onReload, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Filled.Refresh, contentDescription = "Reload", modifier = Modifier.size(15.dp))
                    }
                }
                if (onPickTab != null) {
                    IconButton(
                        onClick = onPickTab,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("split_pick_tab_button")
                    ) {
                        Icon(Icons.Filled.Tab, contentDescription = "Switch pane tab", modifier = Modifier.size(15.dp))
                    }
                } else {
                    IconButton(
                        onClick = onSwap,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("split_swap_button")
                    ) {
                        Icon(Icons.Filled.SwapVert, contentDescription = "Swap panes", modifier = Modifier.size(15.dp))
                    }
                }
                if (onClose != null) {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("split_close_button")
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = "Exit Split Screen", modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Pane Content
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (tab.isStartPage) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background)
                        .clickable {
                            onFocus()
                            onTapUrl()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Filled.Public, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Search or enter URL",
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                }
            } else {
                val webView = getWebView(tab)
                WebViewViewportWithRefreshAndProgress(
                    webView = webView,
                    isLoading = tab.isLoading,
                    loadProgress = tab.progress,
                    pullToRefreshEnabled = false,
                    onRefresh = onReload,
                    swipeNavigateEnabled = false,
                    onSwipeBack = onBack,
                    onSwipeForward = {},
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}

@Composable
private fun SplitDragDivider(
    isVerticalBar: Boolean,
    onDragDeltaPx: (Float) -> Unit,
    onDoubleAction: () -> Unit
) {
    Box(
        modifier = if (isVerticalBar) {
            Modifier
                .width(12.dp)
                .fillMaxHeight()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDragDeltaPx(dragAmount.x)
                    }
                }
                .clickable(onClick = onDoubleAction)
                .testTag("split_divider_handle")
        } else {
            Modifier
                .height(12.dp)
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .pointerInput(Unit) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onDragDeltaPx(dragAmount.y)
                    }
                }
                .clickable(onClick = onDoubleAction)
                .testTag("split_divider_handle")
        },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = if (isVerticalBar) {
                Modifier
                    .width(3.dp)
                    .height(34.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
            } else {
                Modifier
                    .width(38.dp)
                    .height(3.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f))
            }
        )
    }
}
