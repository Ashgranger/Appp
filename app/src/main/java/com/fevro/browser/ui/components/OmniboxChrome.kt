package com.fevro.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NorthWest
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.R
import com.fevro.browser.data.OmniboxPosition
import com.fevro.browser.data.SearchQueryHistoryEntity
import com.fevro.browser.data.ToolbarShortcutAction
import com.fevro.browser.engine.OmniboxBangsEngine
import com.fevro.browser.engine.OmniboxSuggestionRanker
import com.fevro.browser.localization.LocalAppStrings
import com.fevro.browser.ui.theme.LocalIsDarkTheme
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.ui.theme.WarningAmber
import com.fevro.browser.viewmodel.FindInPageState
import com.fevro.browser.viewmodel.OmniboxSuggestion
import com.fevro.browser.viewmodel.SearchEngine
import com.fevro.browser.viewmodel.SuggestionKind
import com.fevro.browser.viewmodel.TabGroup
import com.fevro.browser.viewmodel.TabSession

fun iconForToolbarAction(action: ToolbarShortcutAction): ImageVector = when (action) {
    ToolbarShortcutAction.NONE -> Icons.Rounded.Block
    ToolbarShortcutAction.BOOKMARKS -> Icons.Rounded.Bookmarks
    ToolbarShortcutAction.HISTORY -> Icons.Rounded.History
    ToolbarShortcutAction.DOWNLOADS -> Icons.Rounded.Download
    ToolbarShortcutAction.READING_LIST -> Icons.Rounded.CollectionsBookmark
    ToolbarShortcutAction.NEW_TAB -> Icons.Rounded.Add
    ToolbarShortcutAction.INCOGNITO -> Icons.Rounded.VisibilityOff
    ToolbarShortcutAction.BOOKMARK -> Icons.Rounded.Bookmark
    ToolbarShortcutAction.READER_MODE -> Icons.Rounded.AutoStories
    ToolbarShortcutAction.SHARE -> Icons.Rounded.Share
    ToolbarShortcutAction.TRANSLATE -> Icons.Rounded.Translate
    ToolbarShortcutAction.FIND_IN_PAGE -> Icons.Rounded.Search
    ToolbarShortcutAction.HOME -> Icons.Rounded.Home
    ToolbarShortcutAction.SPLIT_SCREEN -> Icons.Rounded.ViewAgenda
    ToolbarShortcutAction.SITE_NOTES -> Icons.Rounded.EditNote
    ToolbarShortcutAction.COMMAND_PALETTE -> Icons.Rounded.Bolt
    ToolbarShortcutAction.AUTO_SCROLL -> Icons.Rounded.UnfoldMore
    ToolbarShortcutAction.EYE_CARE -> Icons.Rounded.Bedtime
    ToolbarShortcutAction.DEV_TOOLS -> Icons.Rounded.Terminal
    ToolbarShortcutAction.QR_SHARE -> Icons.Rounded.QrCode2
    ToolbarShortcutAction.SCREENSHOT -> Icons.Rounded.PhotoCamera
    ToolbarShortcutAction.ELEMENT_ZAPPER -> Icons.Rounded.Block
    ToolbarShortcutAction.PAGE_MEDIA -> Icons.Rounded.PermMedia
    ToolbarShortcutAction.SAVE_ARCHIVE -> Icons.Rounded.SaveAlt
    ToolbarShortcutAction.BURN_SESSION -> Icons.Rounded.LocalFireDepartment
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowserOmniboxBar(
    tab: TabSession,
    activeTabGroup: TabGroup? = null,
    tabCount: Int,
    position: OmniboxPosition,
    isSiteProtected: Boolean,
    visible: Boolean,
    findInPage: FindInPageState,
    onOmniboxClick: () -> Unit,
    onShieldClick: () -> Unit,
    onSiteInfoClick: () -> Unit = {},
    onReaderClick: () -> Unit,
    onBackClick: () -> Unit,
    onBackLongClick: () -> Unit,
    onForwardClick: () -> Unit,
    onVoiceSearch: () -> Unit = {},
    onReloadOrStopClick: () -> Unit,
    onHomeClick: () -> Unit,
    onTabSwitcherClick: () -> Unit,
    onTabSwitcherLongClick: () -> Unit,
    onMenuClick: () -> Unit,
    onFindQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onCloseFind: () -> Unit,
    onSwitchMode: (incognito: Boolean) -> Unit = {},
    onSwipeSwitchTab: (Int) -> Unit = {},
    swipeTabsEnabled: Boolean = true,
    swipeUpUrlBarForTabs: Boolean = true,
    quickAction1: ToolbarShortcutAction = ToolbarShortcutAction.NONE,
    quickAction2: ToolbarShortcutAction = ToolbarShortcutAction.NONE,
    onQuickActionClick: (ToolbarShortcutAction) -> Unit = {},
    activeSearchEngine: SearchEngine = com.fevro.browser.viewmodel.QuickSwitchSearchEngines.FALLBACK_ENGINES.first(),
    searchEngines: List<SearchEngine> = com.fevro.browser.viewmodel.QuickSwitchSearchEngines.FALLBACK_ENGINES,
    onSelectSearchEngine: (String) -> Unit = {},
    isTransparentBackground: Boolean = false
) {
    val isBottom = position == OmniboxPosition.BOTTOM
    val swipeThresholdPx = with(LocalDensity.current) { 48.dp.toPx() }
    val activeQuickActions = remember(quickAction1, quickAction2) {
        buildList {
            if (quickAction1 != ToolbarShortcutAction.NONE) add(quickAction1)
            if (quickAction2 != ToolbarShortcutAction.NONE && quickAction2 != quickAction1) add(quickAction2)
        }
    }

    AnimatedVisibility(
        visible = visible || findInPage.isActive,
        enter = expandVertically(tween(150)) + fadeIn(tween(130)),
        exit = shrinkVertically(tween(150)) + fadeOut(tween(120))
    ) {
        Surface(
            color = when {
                isTransparentBackground -> Color.Transparent
                tab.isStartPage && !findInPage.isActive -> MaterialTheme.colorScheme.background
                else -> MaterialTheme.colorScheme.surface
            },
            tonalElevation = 0.dp,
            shadowElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(
                        if (isBottom) Modifier.navigationBarsPadding().imePadding()
                        else Modifier.statusBarsPadding()
                    )
            ) {
                if (isBottom) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }

                if (findInPage.isActive) {
                    FindInPageStrip(
                        state = findInPage,
                        onQueryChange = onFindQueryChange,
                        onFindNext = onFindNext,
                        onClose = onCloseFind
                    )
                } else if (!tab.isStartPage) {
                    // Ultra-minimal Single-Row Browsing Bar (~48dp height) for maximum webpage space
                    val totalPageBlocked = tab.blockedCount + tab.strippedParamsCount

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .pointerInput(tab.id, tabCount, swipeTabsEnabled, swipeUpUrlBarForTabs) {
                                if (!swipeUpUrlBarForTabs && (!swipeTabsEnabled || tabCount <= 1)) return@pointerInput
                                var totalX = 0f
                                var totalY = 0f
                                var triggered = false
                                detectDragGestures(
                                    onDragStart = {
                                        totalX = 0f
                                        totalY = 0f
                                        triggered = false
                                    },
                                    onDrag = { _, dragAmount ->
                                        totalX += dragAmount.x
                                        totalY += dragAmount.y
                                        if (!triggered) {
                                            val absX = kotlin.math.abs(totalX)
                                            val absY = kotlin.math.abs(totalY)
                                            if (swipeUpUrlBarForTabs && totalY <= -swipeThresholdPx && absY > absX * 1.15f) {
                                                triggered = true
                                                onTabSwitcherClick()
                                            } else if (swipeTabsEnabled && tabCount > 1 && absX >= swipeThresholdPx && absX > absY * 1.2f) {
                                                triggered = true
                                                // Swipe left -> next tab (+1), swipe right -> previous tab (-1)
                                                onSwipeSwitchTab(if (totalX < 0f) 1 else -1)
                                            }
                                        }
                                    }
                                )
                            }
                            .padding(horizontal = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(0.dp)
                    ) {
                        // Back (Long-press shows tab history)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = onBackClick,
                                    onLongClick = onBackLongClick
                                )
                                .testTag("nav_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Go back",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        // Forward (appears only when forward history is available)
                        AnimatedVisibility(
                            visible = tab.canGoForward,
                            enter = fadeIn(tween(140)) + androidx.compose.animation.expandHorizontally(tween(150)),
                            exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkHorizontally(tween(140))
                        ) {
                            IconButton(
                                onClick = onForwardClick,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("nav_forward_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Go forward",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        // Compact Floating URL Capsule with inline Shield, Lock, generous Domain space, Reader, and Reload
                        val isDark = LocalIsDarkTheme.current
                        val pillLoadProgress = remember(tab.id) { Animatable(0f) }
                        val pillLoadAlpha = remember(tab.id) { Animatable(0f) }

                        LaunchedEffect(tab.id, tab.isLoading, tab.progress) {
                            if (tab.isLoading) {
                                if (pillLoadAlpha.value < 0.05f || pillLoadProgress.value >= 0.99f) {
                                    pillLoadProgress.snapTo(0.06f)
                                }
                                if (pillLoadAlpha.value < 0.99f) {
                                    pillLoadAlpha.animateTo(1f, animationSpec = tween(durationMillis = 120))
                                }
                                val target = (tab.progress / 100f).coerceIn(0.14f, 0.95f)
                                if (target > pillLoadProgress.value) {
                                    pillLoadProgress.animateTo(
                                        targetValue = target,
                                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                                    )
                                }
                            } else if (pillLoadAlpha.value > 0.01f) {
                                pillLoadProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(durationMillis = 160, easing = FastOutSlowInEasing)
                                )
                                pillLoadAlpha.animateTo(
                                    targetValue = 0f,
                                    animationSpec = tween(durationMillis = 220)
                                )
                                pillLoadProgress.snapTo(0f)
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            border = BorderStroke(
                                0.75.dp,
                                if (tab.isIncognito) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(40.dp)
                                .clip(RoundedCornerShape(22.dp))
                                .clickable(onClick = onOmniboxClick)
                                .testTag("omnibox_pill")
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                if (pillLoadAlpha.value > 0.01f && pillLoadProgress.value > 0.01f) {
                                    val primaryColor = MaterialTheme.colorScheme.primary
                                    val primaryChroma = maxOf(primaryColor.red, primaryColor.green, primaryColor.blue) -
                                        minOf(primaryColor.red, primaryColor.green, primaryColor.blue)
                                    val progressTint = if (!tab.isIncognito && primaryChroma < 0.14f) {
                                        MaterialTheme.colorScheme.secondary
                                    } else {
                                        primaryColor
                                    }
                                    val fillBrush = Brush.horizontalGradient(
                                        colors = if (isDark) {
                                            listOf(
                                                progressTint.copy(alpha = 0.03f),
                                                progressTint.copy(alpha = 0.09f)
                                            )
                                        } else {
                                            listOf(
                                                progressTint.copy(alpha = 0.03f),
                                                progressTint.copy(alpha = 0.08f)
                                            )
                                        }
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxHeight()
                                            .fillMaxWidth(pillLoadProgress.value.coerceIn(0f, 1f))
                                            .graphicsLayer { alpha = pillLoadAlpha.value }
                                            .background(fillBrush)
                                            .testTag("omnibox_load_progress_fill")
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(start = 4.dp, end = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                // Inline SwiftShield badge (compact so domain always stays readable on 360dp phones)
                                val showBlockedNumber = totalPageBlocked > 0 && activeQuickActions.isEmpty()
                                Surface(
                                    onClick = onShieldClick,
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSiteProtected) {
                                        ShieldEmerald.copy(alpha = 0.14f)
                                    } else {
                                        WarningAmber.copy(alpha = 0.14f)
                                    },
                                    modifier = Modifier
                                        .height(28.dp)
                                        .testTag("shield_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = if (showBlockedNumber) 6.dp else 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isSiteProtected) Icons.Filled.Shield else Icons.Outlined.Shield,
                                            contentDescription = "Fevro Shield status",
                                            tint = if (isSiteProtected) ShieldEmerald else WarningAmber,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        if (showBlockedNumber) {
                                            Text(
                                                text = if (totalPageBlocked > 99) "99+" else totalPageBlocked.toString(),
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = if (isSiteProtected) ShieldEmerald else WarningAmber,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                // Compact tappable Lock / Site Permissions indicator
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .clickable(onClick = onSiteInfoClick)
                                        .testTag("omnibox_site_info_button")
                                ) {
                                    Icon(
                                        imageVector = when {
                                            tab.isIncognito -> Icons.Filled.VisibilityOff
                                            tab.isSecure -> Icons.Filled.Lock
                                            else -> Icons.Filled.Public
                                        },
                                        contentDescription = "Site permissions and connection security",
                                        tint = when {
                                            tab.isIncognito -> MaterialTheme.colorScheme.primary
                                            tab.isSecure -> ShieldEmerald
                                            else -> WarningAmber
                                        },
                                        modifier = Modifier.size(13.dp)
                                    )
                                }

                                Text(
                                    text = tab.displayHost,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.Medium
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                if (tab.isDesktopMode) {
                                    Icon(
                                        imageVector = Icons.Filled.DesktopWindows,
                                        contentDescription = "Desktop mode active",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }

                                if (tab.isMuted) {
                                    Icon(
                                        imageVector = Icons.Filled.VolumeOff,
                                        contentDescription = "Tab muted",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }

                                // Show 1-tap Reader icon only when article content is detected
                                if (!tab.isLoading && tab.isReaderEligible) {
                                    IconButton(
                                        onClick = onReaderClick,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .testTag("omnibox_reader_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Article,
                                            contentDescription = "Open Reading Mode",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }

                                if (tab.autoRefreshIntervalSec > 0) {
                                    val refreshLabel = if (tab.autoRefreshIntervalSec >= 60 && tab.autoRefreshIntervalSec % 60 == 0) {
                                        "${tab.autoRefreshIntervalSec / 60}m"
                                    } else {
                                        "${tab.autoRefreshIntervalSec}s"
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        modifier = Modifier.testTag("omnibox_auto_refresh_badge")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Autorenew,
                                                contentDescription = "Auto-refresh active",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(11.dp)
                                            )
                                            Text(
                                                text = refreshLabel,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.primary,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }

                                IconButton(
                                    onClick = onReloadOrStopClick,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("reload_stop_button")
                                ) {
                                    Icon(
                                        imageVector = if (tab.isLoading) Icons.Filled.Close else Icons.Filled.Refresh,
                                        contentDescription = if (tab.isLoading) "Stop loading" else "Reload page",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                            }
                        }

                        // Customizable 1-2 Quick Action Shortcuts next to the URL bar
                        activeQuickActions.forEach { action ->
                            val icon = iconForToolbarAction(action)
                            val tint = when (action) {
                                ToolbarShortcutAction.BURN_SESSION -> MaterialTheme.colorScheme.error
                                ToolbarShortcutAction.READER_MODE -> if (tab.isReaderEligible) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                ToolbarShortcutAction.EYE_CARE -> WarningAmber
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            IconButton(
                                onClick = { onQuickActionClick(action) },
                                modifier = Modifier
                                    .size(40.dp)
                                    .testTag("toolbar_quick_action_${action.name.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = action.label,
                                    tint = tint,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }

                        // Compact Tab Switcher Counter (long-press opens new tab)
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = onTabSwitcherClick,
                                    onLongClick = onTabSwitcherLongClick
                                )
                                .testTag("tab_switcher_button")
                        ) {
                            val groupAccent = activeTabGroup?.color?.color
                            val counterColor = when {
                                groupAccent != null -> groupAccent
                                tab.isIncognito -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            groupAccent?.copy(alpha = 0.14f)
                                                ?: androidx.compose.ui.graphics.Color.Transparent
                                        )
                                        .border(
                                            width = 1.8.dp,
                                            color = counterColor,
                                            shape = RoundedCornerShape(7.dp)
                                        )
                                ) {
                                    Text(
                                        text = if (tabCount > 99) "∞" else tabCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = counterColor
                                    )
                                }
                                if (groupAccent != null) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(groupAccent)
                                            .border(
                                                width = 1.2.dp,
                                                color = MaterialTheme.colorScheme.surface,
                                                shape = CircleShape
                                            )
                                            .testTag("tab_switcher_group_dot")
                                    )
                                }
                            }
                        }

                        // Browser Tools Menu
                        IconButton(
                            onClick = onMenuClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("tools_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Browser tools and settings",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                } else if (!isBottom) {
                    // Clean Start Page Top Bar: Segmented Browse/Private pill + Tab counter pill + Menu
                    StartPageTopHeaderBar(
                        isIncognito = tab.isIncognito,
                        tabCount = tabCount,
                        activeTabGroup = activeTabGroup,
                        swipeTabsEnabled = swipeTabsEnabled,
                        swipeThresholdPx = swipeThresholdPx,
                        onSwitchMode = onSwitchMode,
                        onTabSwitcherClick = onTabSwitcherClick,
                        onTabSwitcherLongClick = onTabSwitcherLongClick,
                        onMenuClick = onMenuClick,
                        onSwipeSwitchTab = onSwipeSwitchTab
                    )
                } else {
                    // Slim single navigation row on Start Page when Bottom Bar is selected
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .pointerInput(tab.id, swipeUpUrlBarForTabs) {
                                if (!swipeUpUrlBarForTabs) return@pointerInput
                                var totalX = 0f
                                var totalY = 0f
                                var triggered = false
                                detectDragGestures(
                                    onDragStart = {
                                        totalX = 0f
                                        totalY = 0f
                                        triggered = false
                                    },
                                    onDrag = { _, dragAmount ->
                                        totalX += dragAmount.x
                                        totalY += dragAmount.y
                                        if (!triggered && totalY <= -swipeThresholdPx && kotlin.math.abs(totalY) > kotlin.math.abs(totalX) * 1.15f) {
                                            triggered = true
                                            onTabSwitcherClick()
                                        }
                                    }
                                )
                            }
                            .padding(horizontal = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    enabled = false,
                                    onClick = onBackClick,
                                    onLongClick = onBackLongClick
                                )
                                .testTag("nav_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Go back",
                                tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f),
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        AnimatedVisibility(
                            visible = tab.canGoForward,
                            enter = fadeIn(tween(140)) + androidx.compose.animation.expandHorizontally(tween(150)),
                            exit = fadeOut(tween(120)) + androidx.compose.animation.shrinkHorizontally(tween(140))
                        ) {
                            IconButton(
                                onClick = onForwardClick,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("nav_forward_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Go forward",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        IconButton(
                            onClick = onHomeClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("nav_home_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = "Start Page",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }

                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .combinedClickable(
                                    onClick = onTabSwitcherClick,
                                    onLongClick = onTabSwitcherLongClick
                                )
                                .testTag("tab_switcher_button")
                        ) {
                            val groupAccent = activeTabGroup?.color?.color
                            val counterColor = when {
                                groupAccent != null -> groupAccent
                                tab.isIncognito -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.onSurface
                            }
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(22.dp)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(
                                            groupAccent?.copy(alpha = 0.14f)
                                                ?: androidx.compose.ui.graphics.Color.Transparent
                                        )
                                        .border(
                                            width = 1.8.dp,
                                            color = counterColor,
                                            shape = RoundedCornerShape(7.dp)
                                        )
                                ) {
                                    Text(
                                        text = if (tabCount > 99) "∞" else tabCount.toString(),
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = counterColor
                                    )
                                }
                                if (groupAccent != null) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(8.dp)
                                            .clip(CircleShape)
                                            .background(groupAccent)
                                            .border(
                                                width = 1.2.dp,
                                                color = MaterialTheme.colorScheme.surface,
                                                shape = CircleShape
                                            )
                                            .testTag("tab_switcher_group_dot")
                                    )
                                }
                            }
                        }

                        IconButton(
                            onClick = onMenuClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("tools_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "Browser tools and settings",
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (!isBottom && !tab.isStartPage) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StartPageTopHeaderBar(
    isIncognito: Boolean,
    tabCount: Int,
    activeTabGroup: TabGroup?,
    swipeTabsEnabled: Boolean,
    swipeThresholdPx: Float,
    onSwitchMode: (incognito: Boolean) -> Unit,
    onTabSwitcherClick: () -> Unit,
    onTabSwitcherLongClick: () -> Unit,
    onMenuClick: () -> Unit,
    onSwipeSwitchTab: (Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val isDark = LocalIsDarkTheme.current
    val groupAccent = activeTabGroup?.color?.color
    val pillContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val pillBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.7f)
    val tabCounterColor = when {
        groupAccent != null -> groupAccent
        isIncognito -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurface
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 640.dp)
                .pointerInput(tabCount, swipeTabsEnabled) {
                    if (!swipeTabsEnabled || tabCount <= 1) return@pointerInput
                    var totalX = 0f
                    var totalY = 0f
                    var triggered = false
                    detectDragGestures(
                        onDragStart = {
                            totalX = 0f
                            totalY = 0f
                            triggered = false
                        },
                        onDrag = { _, dragAmount ->
                            totalX += dragAmount.x
                            totalY += dragAmount.y
                            if (!triggered) {
                                val absX = kotlin.math.abs(totalX)
                                val absY = kotlin.math.abs(totalY)
                                if (absX >= swipeThresholdPx && absX > absY * 1.25f) {
                                    triggered = true
                                    onSwipeSwitchTab(if (totalX < 0f) 1 else -1)
                                }
                            }
                        }
                    )
                }
                .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Segmented Browse / Private Pill Switcher
            Surface(
                shape = RoundedCornerShape(50),
                color = pillContainerColor,
                border = BorderStroke(0.75.dp, pillBorderColor),
                modifier = Modifier
                    .weight(1f)
                    .height(46.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StartPageTopModeSegment(
                        icon = Icons.Rounded.Explore,
                        label = strings.browseMode,
                        selected = !isIncognito,
                        isPrivateSegment = false,
                        onClick = { if (isIncognito) onSwitchMode(false) },
                        tag = "start_mode_standard",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                    StartPageTopModeSegment(
                        icon = Icons.Rounded.VisibilityOff,
                        label = strings.privateMode,
                        selected = isIncognito,
                        isPrivateSegment = true,
                        onClick = { if (!isIncognito) onSwitchMode(true) },
                        tag = "start_mode_incognito",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    )
                }
            }

            // Rounded Tab Counter Pill (Tap opens tabs, long-press opens new tab)
            Surface(
                shape = RoundedCornerShape(50),
                color = groupAccent?.copy(alpha = 0.16f) ?: pillContainerColor,
                border = BorderStroke(
                    width = 0.75.dp,
                    color = groupAccent?.copy(alpha = 0.6f) ?: pillBorderColor
                ),
                modifier = Modifier
                    .height(46.dp)
                    .clip(RoundedCornerShape(50))
                    .combinedClickable(
                        onClick = onTabSwitcherClick,
                        onLongClick = onTabSwitcherLongClick
                    )
                    .testTag("tab_switcher_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(17.dp)
                            .border(
                                width = 1.7.dp,
                                color = tabCounterColor,
                                shape = RoundedCornerShape(4.5.dp)
                            )
                    )
                    Text(
                        text = if (tabCount > 99) "∞" else tabCount.toString(),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = tabCounterColor,
                        maxLines = 1
                    )
                    if (groupAccent != null) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(groupAccent)
                                .testTag("tab_switcher_group_dot")
                        )
                    }
                }
            }

            // Tools & Settings Overflow Menu
            IconButton(
                onClick = onMenuClick,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("tools_menu_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Browser tools and settings",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun StartPageTopModeSegment(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    isPrivateSegment: Boolean,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val targetBg = when {
        !selected -> Color.Transparent
        isPrivateSegment -> MaterialTheme.colorScheme.primary
        isDark -> MaterialTheme.colorScheme.onSurface
        else -> MaterialTheme.colorScheme.surface
    }
    val targetContent = when {
        !selected -> MaterialTheme.colorScheme.onSurfaceVariant
        isPrivateSegment -> MaterialTheme.colorScheme.onPrimary
        isDark -> MaterialTheme.colorScheme.surfaceContainerLowest
        else -> MaterialTheme.colorScheme.onSurface
    }
    val bgColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(180),
        label = "start_top_mode_bg_$tag"
    )
    val contentColor by animateColorAsState(
        targetValue = targetContent,
        animationSpec = tween(180),
        label = "start_top_mode_fg_$tag"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        shadowElevation = if (selected && !isDark) 1.5.dp else 0.dp,
        modifier = modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                softWrap = false
            )
        }
    }
}

@Composable
fun FindInPageStrip(
    state: FindInPageState,
    onQueryChange: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onClose: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.Search,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp)
        )
        BasicTextField(
            value = state.query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onFindNext(true) }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .testTag("find_in_page_input"),
            decorationBox = { inner ->
                if (state.query.isEmpty()) {
                    Text(
                        text = "Find in page...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                inner()
            }
        )
        Text(
            text = if (state.query.isBlank()) "" else "${state.activeMatchIndex}/${state.totalMatches}",
            style = MonoCodeStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        IconButton(
            onClick = { onFindNext(false) },
            enabled = state.totalMatches > 0,
            modifier = Modifier.size(40.dp).testTag("find_prev_button")
        ) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "Previous match")
        }
        IconButton(
            onClick = { onFindNext(true) },
            enabled = state.totalMatches > 0,
            modifier = Modifier.size(40.dp).testTag("find_next_button")
        ) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "Next match")
        }
        IconButton(
            onClick = onClose,
            modifier = Modifier.size(40.dp).testTag("find_close_button")
        ) {
            Icon(Icons.Filled.Close, contentDescription = "Close find in page")
        }
    }
}

@Composable
fun OmniboxSearchOverlay(
    query: String,
    suggestions: List<OmniboxSuggestion>,
    inlineCompletion: String? = null,
    isLoadingRemoteSuggestions: Boolean,
    liveSuggestionsEnabled: Boolean,
    searchBangsEnabled: Boolean = true,
    instantAnswer: String?,
    matchingOpenTabs: List<TabSession>,
    searchEngines: List<SearchEngine>,
    activeSearchEngine: SearchEngine,
    isBottomBar: Boolean,
    isIncognito: Boolean,
    mostSearchedQueries: List<SearchQueryHistoryEntity> = emptyList(),
    onQueryChange: (String, String) -> Unit,
    onSubmit: (String, String?) -> Unit,
    onSuggestionClick: (String) -> Unit,
    onSwitchToOpenTab: (String) -> Unit,
    onCopyInstantAnswer: (String) -> Unit,
    onDeleteMostSearched: (String) -> Unit = {},
    onClearMostSearched: () -> Unit = {},
    consumedClipboardUrls: Set<String> = emptySet(),
    onConsumeClipboardUrl: (String) -> Unit = {},
    currentPageTitle: String = "",
    currentPageUrl: String = "",
    onCopyCurrentUrl: (String) -> Unit = {},
    onShareCurrentUrl: (String) -> Unit = {},
    onVoiceSearch: (selectedEngineId: String) -> Unit = {},
    onSelectSearchEngine: (String) -> Unit = {},
    onDismiss: () -> Unit
) {
    val focusRequester = remember { FocusRequester() }
    val strings = LocalAppStrings.current
    val clipboard = LocalClipboardManager.current
    val rawClipboardText = remember { clipboard.getText()?.text?.trim().orEmpty() }
    var dismissedClipboardLocally by remember(rawClipboardText) { mutableStateOf(false) }
    val clipboardText = remember(rawClipboardText, consumedClipboardUrls, dismissedClipboardLocally) {
        if (rawClipboardText.isNotEmpty() && !dismissedClipboardLocally && rawClipboardText !in consumedClipboardUrls) {
            rawClipboardText
        } else ""
    }
    var selectedEngineId by remember(activeSearchEngine.id) { mutableStateOf(activeSearchEngine.id) }
    var textFieldValue by remember {
        mutableStateOf(TextFieldValue(text = query, selection = TextRange(0, query.length)))
    }
    val bangMatch = remember(textFieldValue.text, searchBangsEnabled) {
        if (searchBangsEnabled) OmniboxBangsEngine.parseBangQuery(textFieldValue.text) else null
    }
    val bangSuggestions = remember(textFieldValue.text, searchBangsEnabled) {
        if (searchBangsEnabled) OmniboxBangsEngine.suggestBangs(textFieldValue.text, limit = 8) else emptyList()
    }

    LaunchedEffect(query) {
        if (query != textFieldValue.text) {
            textFieldValue = TextFieldValue(query, TextRange(query.length))
        }
    }

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .imePadding()
        ) {
            val inputCard: @Composable () -> Unit = {
                Surface(
                    color = MaterialTheme.colorScheme.background,
                    tonalElevation = 0.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(26.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = 1.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 6.dp)
                            ) {
                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier
                                        .size(40.dp)
                                        .testTag("omnibox_dismiss_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = "Cancel search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                if (isIncognito) {
                                    Icon(
                                        imageVector = Icons.Filled.VisibilityOff,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                BasicTextField(
                                    value = textFieldValue,
                                    onValueChange = {
                                        textFieldValue = it
                                        onQueryChange(it.text, selectedEngineId)
                                    },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(onGo = {
                                        onSubmit(textFieldValue.text, selectedEngineId)
                                    }),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(horizontal = 4.dp)
                                        .focusRequester(focusRequester)
                                        .testTag("omnibox_input"),
                                    decorationBox = { inner ->
                                        if (textFieldValue.text.isEmpty()) {
                                            Text(
                                                text = if (isIncognito) strings.privateSearchOrUrl else strings.searchOrEnterUrl,
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        inner()
                                    }
                                )
                                if (textFieldValue.text.isNotEmpty()) {
                                    IconButton(
                                        onClick = {
                                            textFieldValue = TextFieldValue("")
                                            onQueryChange("", selectedEngineId)
                                        },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .testTag("omnibox_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Clear URL",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onVoiceSearch(selectedEngineId) },
                                        modifier = Modifier
                                            .size(34.dp)
                                            .testTag("omnibox_voice_search_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Mic,
                                            contentDescription = "Voice search",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Surface(
                                        onClick = { onSubmit(textFieldValue.text, selectedEngineId) },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .testTag("omnibox_go_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                                contentDescription = "Go or search",
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                } else {
                                    Surface(
                                        onClick = { onVoiceSearch(selectedEngineId) },
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                        modifier = Modifier
                                            .size(38.dp)
                                            .testTag("omnibox_voice_search_button")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Rounded.Mic,
                                                contentDescription = "Voice search",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(19.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        // Instant Search Engine Switcher Pills
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            searchEngines.forEach { engine ->
                                val isSelected = selectedEngineId == engine.id
                                Surface(
                                    onClick = {
                                        selectedEngineId = engine.id
                                        onQueryChange(textFieldValue.text, engine.id)
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    border = if (isSelected) null else BorderStroke(
                                        0.75.dp,
                                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    )
                                ) {
                                    Text(
                                        text = engine.name,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }

                        // Quick URL Suffix Helper Strip
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(top = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf("https://", ".com", ".org", ".dev", ".io", "/").forEach { token ->
                                Surface(
                                    onClick = {
                                        val next = textFieldValue.text + token
                                        textFieldValue = TextFieldValue(next, TextRange(next.length))
                                        onQueryChange(next, selectedEngineId)
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = token,
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }

                        if (isLoadingRemoteSuggestions) {
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(2.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .testTag("omnibox_suggestions_loading"),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        } else if (isIncognito && liveSuggestionsEnabled && textFieldValue.text.trim().length >= 2) {
                            Row(
                                modifier = Modifier.padding(top = 6.dp, start = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.VisibilityOff,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "Live search suggestions paused in Incognito",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (!isBottomBar) {
                inputCard()
            }

            LazyColumn(
                modifier = Modifier.weight(1f),
                reverseLayout = isBottomBar,
                contentPadding = PaddingValues(vertical = 8.dp)
            ) {
                // Current Open Page Actions (Copy URL / Share / Edit)
                if (currentPageUrl.isNotBlank()) {
                    item(key = "omnibox_current_page_card") {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = BorderStroke(
                                width = 0.75.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                            ),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("omnibox_current_page_card")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (currentPageUrl.startsWith("https://", ignoreCase = true)) {
                                                Icons.Filled.Lock
                                            } else {
                                                Icons.Filled.Public
                                            },
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = currentPageTitle.ifBlank { "Current page" },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = currentPageUrl,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Surface(
                                    onClick = { onCopyCurrentUrl(currentPageUrl) },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("omnibox_copy_current_url")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "Copy site URL",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Copy",
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onShareCurrentUrl(currentPageUrl) },
                                    modifier = Modifier.testTag("omnibox_share_current_url")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Share,
                                        contentDescription = "Share site URL",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Live Omnibox Quick Search Bang Detection (!g, !gh, !w, !yt, !rd, !mdn)
                if (bangMatch != null) {
                    item(key = "omnibox_bang_match") {
                        Surface(
                            onClick = { onSuggestionClick(bangMatch.resolvedUrl) },
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("omnibox_bang_match_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.primary
                                ) {
                                    Text(
                                        text = "!${bangMatch.bang.trigger}",
                                        style = MonoCodeStyle.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (bangMatch.cleanQuery.isBlank()) {
                                            "Open ${bangMatch.bang.name}"
                                        } else {
                                            "Search ${bangMatch.bang.name}"
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = bangMatch.cleanQuery.ifBlank { bangMatch.bang.homeUrl },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.Bolt,
                                    contentDescription = "Quick Search Bang",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                if (bangSuggestions.isNotEmpty()) {
                    item(key = "omnibox_bang_suggestions") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 4.dp)
                                .testTag("omnibox_bang_suggestions_row"),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            bangSuggestions.forEach { bang ->
                                Surface(
                                    onClick = {
                                        val next = "!${bang.trigger} "
                                        textFieldValue = TextFieldValue(next, TextRange(next.length))
                                        onQueryChange(next, selectedEngineId)
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.testTag("omnibox_bang_chip_${bang.trigger}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = "!${bang.trigger}",
                                            style = MonoCodeStyle.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = bang.shortLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Chrome / Arc-inspired Instant Math Calculator Card
                if (instantAnswer != null) {
                    item(key = "instant_calculator_answer") {
                        Surface(
                            onClick = {
                                clipboard.setText(AnnotatedString(instantAnswer))
                                onCopyInstantAnswer(instantAnswer)
                            },
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("omnibox_instant_answer_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Calculate,
                                    contentDescription = null,
                                    tint = ShieldEmerald,
                                    modifier = Modifier.size(22.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Instant Calculation",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                    )
                                    Text(
                                        text = "= $instantAnswer",
                                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = "Copy result",
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Inline Domain Autocomplete Pill (e.g. typing "git" -> "github.com")
                if (!inlineCompletion.isNullOrBlank() && textFieldValue.text.isNotBlank()) {
                    item(key = "inline_autocomplete_chip") {
                        Surface(
                            onClick = { onSubmit(inlineCompletion, selectedEngineId) },
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 5.dp)
                                .testTag("omnibox_inline_completion_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Public,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Quick Go",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = inlineCompletion,
                                        style = MonoCodeStyle.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        textFieldValue = TextFieldValue(inlineCompletion, TextRange(inlineCompletion.length))
                                        onQueryChange(inlineCompletion, selectedEngineId)
                                    },
                                    modifier = Modifier
                                        .size(34.dp)
                                        .testTag("omnibox_inline_fill_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.NorthWest,
                                        contentDescription = "Complete address",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Clipboard Quick Paste & Go / Paste & Search Chip
                if (clipboardText.isNotEmpty() && clipboardText != query) {
                    item(key = "clipboard_paste") {
                        val isClipboardUrl = remember(clipboardText) {
                            OmniboxSuggestionRanker.looksLikeUrl(clipboardText)
                        }
                        Surface(
                            onClick = {
                                dismissedClipboardLocally = true
                                onConsumeClipboardUrl(clipboardText)
                                onSubmit(clipboardText, selectedEngineId)
                            },
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("clipboard_go_chip")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    Icons.Filled.ContentPaste,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isClipboardUrl) "Paste & Go" else "Paste & Search",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    Text(
                                        text = clipboardText,
                                        style = MonoCodeStyle,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Surface(
                                    onClick = {
                                        textFieldValue = TextFieldValue(clipboardText, TextRange(clipboardText.length))
                                        onQueryChange(clipboardText, selectedEngineId)
                                        dismissedClipboardLocally = true
                                    },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                                    modifier = Modifier.testTag("clipboard_paste_edit_chip")
                                ) {
                                    Text(
                                        text = "Paste",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        dismissedClipboardLocally = true
                                        onConsumeClipboardUrl(clipboardText)
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Dismiss clipboard chip",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Most Searched Section when search box is empty (non-Incognito)
                if (!isIncognito && textFieldValue.text.isBlank() && mostSearchedQueries.isNotEmpty()) {
                    item(key = "most_searched_section") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                                .testTag("omnibox_most_searched_section"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.TrendingUp,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Most Searched",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Text(
                                    text = "Clear",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { onClearMostSearched() }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                        .testTag("omnibox_clear_most_searched")
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                mostSearchedQueries.take(8).forEach { entry ->
                                    Surface(
                                        onClick = { onSubmit(entry.query, selectedEngineId) },
                                        shape = RoundedCornerShape(20.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.testTag("omnibox_most_searched_chip")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.TrendingUp,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = entry.query,
                                                style = MaterialTheme.typography.labelLarge,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            IconButton(
                                                onClick = { onDeleteMostSearched(entry.normalizedQuery) },
                                                modifier = Modifier.size(22.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Close,
                                                    contentDescription = "Remove saved search",
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(13.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                                modifier = Modifier.padding(top = 4.dp)
                            )
                        }
                    }
                }

                // Direct Search Action Row
                if (textFieldValue.text.isNotBlank()) {
                    item(key = "direct_go") {
                        val engineName = searchEngines.firstOrNull { it.id == selectedEngineId }?.name ?: "Web"
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSubmit(textFieldValue.text, selectedEngineId) }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("omnibox_submit_row"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                text = "Go or search with $engineName: \"${textFieldValue.text}\"",
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                items(suggestions, key = { "${it.kind}_${it.tabId ?: ""}_${it.url.ifBlank { it.title }}" }) { item ->
                    val isQuerySuggestion = item.kind == SuggestionKind.WEB_SEARCH || item.kind == SuggestionKind.MOST_SEARCHED
                    val isOpenTab = item.kind == SuggestionKind.OPEN_TAB && !item.tabId.isNullOrBlank()
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                when {
                                    isOpenTab -> onSwitchToOpenTab(item.tabId!!)
                                    isQuerySuggestion -> onSubmit(item.title, selectedEngineId)
                                    else -> onSuggestionClick(item.url)
                                }
                            }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .testTag(
                                when (item.kind) {
                                    SuggestionKind.OPEN_TAB -> "omnibox_switch_tab_${item.tabId}"
                                    SuggestionKind.MOST_SEARCHED -> "omnibox_most_searched_suggestion"
                                    SuggestionKind.WEB_SEARCH -> "omnibox_web_suggestion"
                                    else -> "omnibox_local_suggestion"
                                }
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = when (item.kind) {
                                SuggestionKind.OPEN_TAB -> Icons.Filled.Tab
                                SuggestionKind.MOST_SEARCHED -> Icons.Rounded.TrendingUp
                                SuggestionKind.BOOKMARK -> Icons.Filled.Bookmark
                                SuggestionKind.HISTORY -> Icons.Filled.History
                                SuggestionKind.WEB_SEARCH -> Icons.Filled.Search
                            },
                            contentDescription = null,
                            tint = when (item.kind) {
                                SuggestionKind.OPEN_TAB -> MaterialTheme.colorScheme.primary
                                SuggestionKind.MOST_SEARCHED -> MaterialTheme.colorScheme.primary
                                SuggestionKind.BOOKMARK -> MaterialTheme.colorScheme.primary
                                SuggestionKind.WEB_SEARCH -> MaterialTheme.colorScheme.secondary
                                SuggestionKind.HISTORY -> MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isQuerySuggestion || isOpenTab) FontWeight.Medium else FontWeight.Normal
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                val badgeLabel = when (item.kind) {
                                    SuggestionKind.OPEN_TAB -> "Open tab"
                                    SuggestionKind.BOOKMARK -> "Bookmark"
                                    SuggestionKind.HISTORY -> "History"
                                    else -> null
                                }
                                if (badgeLabel != null) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (isOpenTab) {
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                                        }
                                    ) {
                                        Text(
                                            text = badgeLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isOpenTab) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            when (item.kind) {
                                SuggestionKind.OPEN_TAB -> {
                                    Text(
                                        text = "Switch to tab • ${OmniboxSuggestionRanker.extractHost(item.url).ifBlank { item.url }}",
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                SuggestionKind.MOST_SEARCHED -> {
                                    Text(
                                        text = "Most searched",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                SuggestionKind.WEB_SEARCH -> {
                                    Text(
                                        text = if (item.engineName.isNotBlank()) "Search with ${item.engineName}" else "Web search suggestion",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                else -> {
                                    Text(
                                        text = item.url,
                                        style = MonoCodeStyle,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        if (isOpenTab) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = "Switch",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    val insertText = if (isQuerySuggestion) "${item.title} " else item.url
                                    textFieldValue = TextFieldValue(insertText, TextRange(insertText.length))
                                    onQueryChange(insertText, selectedEngineId)
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.NorthWest,
                                    contentDescription = if (isQuerySuggestion) "Refine search query" else "Insert URL into search box",
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (isBottomBar) {
                inputCard()
            }
        }
    }
}
