package com.fevro.browser.ui.screens

import android.net.Uri
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.fevro.browser.R
import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.NewsCardStyle
import com.fevro.browser.data.StartPageStyle
import com.fevro.browser.data.StartPageWallpaper
import com.fevro.browser.engine.NewsArticle
import com.fevro.browser.engine.NewsCategory
import com.fevro.browser.ui.components.CompactNewsCard
import com.fevro.browser.ui.components.FavoriteSiteIcon
import com.fevro.browser.ui.components.FeaturedNewsCard
import com.fevro.browser.ui.components.NewsCategoryStrip
import com.fevro.browser.ui.components.NewsErrorCard
import com.fevro.browser.ui.components.NewsLoadingPlaceholder
import com.fevro.browser.localization.LocalAppStrings
import com.fevro.browser.ui.theme.LocalIsDarkTheme
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.viewmodel.MostVisitedSite

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun StartPageView(
    isIncognito: Boolean,
    preferences: BrowserPreferencesState,
    activeSearchEngineName: String,
    mostVisitedSites: List<MostVisitedSite>,
    speedDials: List<BookmarkEntity>,
    selectedNewsCategory: NewsCategory,
    enabledNewsCategories: List<NewsCategory> = NewsCategory.entries.filter { it != NewsCategory.CUSTOM },
    newsArticles: List<NewsArticle>,
    isLoadingNews: Boolean,
    newsError: String?,
    onOpenOmnibox: () -> Unit,
    onOpenQrScanner: () -> Unit = {},
    onVoiceSearch: () -> Unit = {},
    onNavigateUrl: (String) -> Unit,
    onOpenInNewTab: (url: String, incognito: Boolean) -> Unit,
    onSwitchMode: (incognito: Boolean) -> Unit,
    onBurnSession: () -> Unit,
    onPinMostVisited: (MostVisitedSite) -> Unit,
    onDismissMostVisited: (String) -> Unit,
    onRestoreDismissedMostVisited: () -> Unit,
    onAddSpeedDial: (title: String, url: String) -> Unit,
    onUpdateSpeedDial: (BookmarkEntity, String, String) -> Unit = { _, _, _ -> },
    onDeleteSpeedDial: (Long) -> Unit,
    onSelectNewsCategory: (NewsCategory) -> Unit,
    onRefreshNews: () -> Unit,
    onToggleShowNews: (Boolean) -> Unit = {},
    onOpenNewsFeedManager: () -> Unit = {},
    onMuteNewsSource: (String) -> Unit = {},
    isDefaultBrowser: Boolean,
    showDelayedDefaultBrowserPrompt: Boolean = false,
    onRequestSetDefaultBrowser: () -> Unit,
    onDismissDefaultBrowserPrompt: () -> Unit,
    onAutoDismissDefaultBrowserPrompt: () -> Unit = {},
    onDefaultBrowserPromptShown: () -> Unit = {},
    consumedClipboardUrls: Set<String> = emptySet(),
    onConsumeClipboardUrl: (String) -> Unit = {},
    onOpenCustomization: () -> Unit,
    onOpenSettings: () -> Unit,
    isOnline: Boolean = true,
    onOpenNetworkSettings: () -> Unit = {},
    applyTopStatusBarPadding: Boolean = false,
    showTopModeBar: Boolean = true,
    renderWallpaperBackdrop: Boolean = true,
    onScrollPositionChanged: (firstVisibleIndex: Int, scrollOffsetPx: Int) -> Unit = { _, _ -> }
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingBookmark by remember { mutableStateOf<BookmarkEntity?>(null) }
    var renamingBookmark by remember { mutableStateOf<BookmarkEntity?>(null) }
    var selectedMostVisited by remember { mutableStateOf<MostVisitedSite?>(null) }
    var selectedArticleForMenu by remember { mutableStateOf<NewsArticle?>(null) }
    var showBurnConfirm by remember { mutableStateOf(false) }
    val strings = LocalAppStrings.current

    val clipboard = LocalClipboardManager.current
    val rawClipboardUrl = remember {
        runCatching {
            clipboard.getText()?.text?.trim()?.takeIf {
                it.startsWith("http://", true) || it.startsWith("https://", true)
            }
        }.getOrNull()
    }
    var clipboardDismissedLocally by remember(rawClipboardUrl) { mutableStateOf(false) }
    val clipboardUrl = remember(rawClipboardUrl, consumedClipboardUrls, clipboardDismissedLocally) {
        if (rawClipboardUrl != null && !clipboardDismissedLocally && rawClipboardUrl !in consumedClipboardUrls) {
            rawClipboardUrl
        } else null
    }

    // Mark the copied clipboard URL as shown once the user leaves Start Page so it is only shown once
    DisposableEffect(clipboardUrl) {
        onDispose {
            if (clipboardUrl != null) {
                onConsumeClipboardUrl(clipboardUrl)
            }
        }
    }

    val isDarkTheme = LocalIsDarkTheme.current
    val hasWallpaper = !isIncognito && preferences.startPageWallpaper != StartPageWallpaper.NONE
    val dimAlpha = (preferences.wallpaperDimAmount / 100f).coerceIn(0f, 0.85f)

    val topStatusInset = if (applyTopStatusBarPadding) {
        WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    } else {
        0.dp
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (hasWallpaper && !renderWallpaperBackdrop) Color.Transparent
                else MaterialTheme.colorScheme.background
            ),
        contentAlignment = Alignment.TopCenter
    ) {
        if (hasWallpaper && renderWallpaperBackdrop) {
            StartPageWallpaperBackdrop(
                wallpaper = preferences.startPageWallpaper,
                customUri = preferences.customWallpaperUri,
                dimAlpha = dimAlpha,
                blurRadiusDp = preferences.wallpaperBlurAmount,
                isDarkTheme = isDarkTheme,
                modifier = Modifier.fillMaxSize()
            )
        }
        val listState = rememberLazyListState()
        val scrollPosition by remember {
            derivedStateOf {
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            }
        }
        LaunchedEffect(scrollPosition) {
            onScrollPositionChanged(scrollPosition.first, scrollPosition.second)
        }
        if (preferences.startPageStyle == StartPageStyle.MODERN) {
            ModernStartPageContent(
                listState = listState,
                topStatusInset = topStatusInset,
                isDarkTheme = isDarkTheme,
                hasWallpaper = hasWallpaper,
                isIncognito = isIncognito,
                showTopModeBar = showTopModeBar,
                strings = strings,
                preferences = preferences,
                activeSearchEngineName = activeSearchEngineName,
                clipboardUrl = clipboardUrl,
                mostVisitedSites = mostVisitedSites,
                speedDials = speedDials,
                selectedNewsCategory = selectedNewsCategory,
                enabledNewsCategories = enabledNewsCategories,
                newsArticles = newsArticles,
                isLoadingNews = isLoadingNews,
                newsError = newsError,
                isOnline = isOnline,
                showDelayedDefaultBrowserPrompt = showDelayedDefaultBrowserPrompt && !isDefaultBrowser && !isIncognito,
                onRequestSetDefaultBrowser = onRequestSetDefaultBrowser,
                onDismissDefaultBrowserPrompt = onDismissDefaultBrowserPrompt,
                onAutoDismissDefaultBrowserPrompt = onAutoDismissDefaultBrowserPrompt,
                onDefaultBrowserPromptShown = onDefaultBrowserPromptShown,
                onSwitchMode = onSwitchMode,
                onOpenSettings = onOpenSettings,
                onOpenOmnibox = onOpenOmnibox,
                onOpenQrScanner = onOpenQrScanner,
                onVoiceSearch = onVoiceSearch,
                onConsumeClipboardUrl = onConsumeClipboardUrl,
                onDismissClipboardLocally = { clipboardDismissedLocally = true },
                onNavigateUrl = onNavigateUrl,
                onSelectMostVisited = { selectedMostVisited = it },
                onSelectSpeedDialForEdit = { editingBookmark = it },
                onAddSpeedDialClick = { showAddDialog = true },
                onSelectNewsCategory = onSelectNewsCategory,
                onOpenNewsFeedManager = onOpenNewsFeedManager,
                onRefreshNews = onRefreshNews,
                onOpenNetworkSettings = onOpenNetworkSettings,
                onSelectArticleForMenu = { selectedArticleForMenu = it }
            )
        } else {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 640.dp),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = topStatusInset + 10.dp,
                bottom = 14.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Minimalist Top Utility Bar: Mode Switcher + Settings (shown only when using Bottom Bar)
            if (showTopModeBar) {
                item(key = "top_mode_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDarkTheme) 0.55f else 0.72f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
                        ) {
                            Row(
                                modifier = Modifier.padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ModePillItem(
                                    icon = Icons.Rounded.Explore,
                                    label = strings.browseMode,
                                    selected = !isIncognito,
                                    onClick = { if (isIncognito) onSwitchMode(false) },
                                    tag = "start_mode_standard"
                                )
                                ModePillItem(
                                    icon = Icons.Rounded.VisibilityOff,
                                    label = strings.privateMode,
                                    selected = isIncognito,
                                    onClick = { if (!isIncognito) onSwitchMode(true) },
                                    tag = "start_mode_incognito"
                                )
                            }
                        }

                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("start_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Browser settings",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // Generous calm spacing above the search pill
            item(key = "top_breathing_space") {
                val topGap = when {
                    showTopModeBar && isIncognito -> 28.dp
                    showTopModeBar -> 20.dp
                    isIncognito -> 18.dp
                    else -> 12.dp
                }
                Spacer(Modifier.height(topGap))
            }

            // 2. Minimalist Search Pill
            item(key = "start_search_capsule") {
                Surface(
                    onClick = onOpenOmnibox,
                    shape = RoundedCornerShape(28.dp),
                    color = if (isDarkTheme) {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        width = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDarkTheme) 0.65f else 0.9f)
                    ),
                    shadowElevation = if (isDarkTheme) 0.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("start_compact_search_button")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 18.dp, end = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isIncognito) Icons.Rounded.VisibilityOff else Icons.Rounded.Search,
                            contentDescription = "Search or enter URL",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (isIncognito) strings.privateSearchOrUrl else strings.searchOrEnterWebsite,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = activeSearchEngineName,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            maxLines = 1
                        )
                        IconButton(
                            onClick = onOpenQrScanner,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("start_qr_scanner_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = "Scan QR code",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(
                            onClick = onVoiceSearch,
                            modifier = Modifier
                                .testTag("start_voice_search_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Voice search",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(21.dp)
                            )
                        }
                    }
                }
            }

            // Delayed, dismissible default browser prompt (only shown after user explores Fevro)
            if (showDelayedDefaultBrowserPrompt && !isDefaultBrowser && !isIncognito && clipboardUrl == null) {
                item(key = "delayed_default_browser_banner") {
                    DelayedDefaultBrowserBanner(
                        onSetDefault = onRequestSetDefaultBrowser,
                        onDismiss = onDismissDefaultBrowserPrompt,
                        onAutoDismiss = onAutoDismissDefaultBrowserPrompt,
                        onShown = onDefaultBrowserPromptShown
                    )
                }
            }

            // One-Time Clipboard Paste-and-Go Pill
            if (clipboardUrl != null) {
                item(key = "clipboard_quick_banner") {
                    Surface(
                        onClick = {
                            clipboardDismissedLocally = true
                            onConsumeClipboardUrl(clipboardUrl)
                            onNavigateUrl(clipboardUrl)
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_clipboard_go_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentPaste,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = strings.openCopiedLink,
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = clipboardUrl,
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboardDismissedLocally = true
                                    onConsumeClipboardUrl(clipboardUrl)
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .size(34.dp)
                                    .testTag("start_clipboard_dismiss")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss copied link",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            if (!isIncognito) {
                // 3. Most Visited Single-Row Horizontal Slider (Chrome & Brave style, collapses when empty)
                if (preferences.startPageShowMostVisited && mostVisitedSites.isNotEmpty()) {
                    item(key = "most_visited_header") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = strings.mostVisited,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                            )
                            if (preferences.dismissedMostVisitedHosts.isNotEmpty()) {
                                TextButton(
                                    onClick = onRestoreDismissedMostVisited,
                                    modifier = Modifier.testTag("restore_most_visited_button")
                                ) {
                                    Text(strings.restoreHidden)
                                }
                            }
                        }
                    }

                    item(key = "most_visited_slider_row") {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("most_visited_carousel"),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(mostVisitedSites, key = { "mv_${it.host}" }) { site ->
                                MostVisitedTile(
                                    site = site,
                                    tileShape = preferences.shortcutTileShape,
                                    tileStyle = preferences.shortcutTileStyle,
                                    showLabel = preferences.showShortcutLabels,
                                    hasWallpaper = hasWallpaper,
                                    onClick = { onNavigateUrl(site.url) },
                                    onLongClick = { selectedMostVisited = site }
                                )
                            }
                        }
                    }
                }

                // 4. Clean Shortcuts Grid (configurable visibility, columns, shape, style, labels)
                if (preferences.startPageShowShortcuts) {
                    if (speedDials.isEmpty()) {
                        item(key = "speed_dial_empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 6.dp)
                                    .testTag("speed_dial_empty_state"),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    onClick = { showAddDialog = true },
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                                    modifier = Modifier.testTag("add_speed_dial_button")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = strings.addPin,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        val cols = preferences.speedDialColumns.coerceIn(3, 5)
                        val gridEntries: List<BookmarkEntity?> = speedDials + listOf(null)
                        val rows = gridEntries.chunked(cols)

                        items(rows.size, key = { "sd_row_$it" }) { rowIndex ->
                            val rowItems = rows[rowIndex]
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                rowItems.forEach { dial ->
                                    if (dial != null) {
                                        SpeedDialTile(
                                            bookmark = dial,
                                            tileShape = preferences.shortcutTileShape,
                                            tileStyle = preferences.shortcutTileStyle,
                                            showLabel = preferences.showShortcutLabels,
                                            hasWallpaper = hasWallpaper,
                                            onClick = { onNavigateUrl(dial.url) },
                                            onLongClick = { editingBookmark = dial },
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        AddFavoriteGridTile(
                                            tileShape = preferences.shortcutTileShape,
                                            tileStyle = preferences.shortcutTileStyle,
                                            showLabel = preferences.showShortcutLabels,
                                            hasWallpaper = hasWallpaper,
                                            onClick = { showAddDialog = true },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                                repeat(cols - rowItems.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }

                // 5. Scroll-Down Live News Feed Section (spaced cleanly below shortcuts)
                if (preferences.startPageShowNews) {
                    item(key = "news_category_strip") {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 52.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            androidx.compose.material3.HorizontalDivider(
                                thickness = 0.5.dp,
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "NEWS",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Surface(
                                        onClick = onOpenNewsFeedManager,
                                        shape = RoundedCornerShape(50),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isDarkTheme) 0.48f else 0.62f),
                                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                        modifier = Modifier
                                            .minimumInteractiveComponentSize()
                                            .testTag("start_manage_news_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Tune,
                                                contentDescription = "Manage news feeds",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Text(
                                                text = "Manage",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                                NewsCategoryStrip(
                                    selectedCategory = selectedNewsCategory,
                                    onSelectCategory = onSelectNewsCategory,
                                    categories = enabledNewsCategories,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }

                    when {
                        isLoadingNews && newsArticles.isEmpty() -> {
                            item(key = "news_loading_skeleton") {
                                NewsLoadingPlaceholder()
                            }
                        }
                        newsError != null && newsArticles.isEmpty() -> {
                            item(key = "news_error_card") {
                                NewsErrorCard(
                                    message = newsError,
                                    isOnline = isOnline,
                                    onRetry = onRefreshNews,
                                    onOpenNetworkSettings = onOpenNetworkSettings
                                )
                            }
                        }
                        newsArticles.isNotEmpty() -> {
                            itemsIndexed(newsArticles, key = { _, article -> article.id }) { idx, article ->
                                if (idx == 0 && preferences.newsCardStyle == NewsCardStyle.MAGAZINE) {
                                    FeaturedNewsCard(
                                        article = article,
                                        showThumbnail = preferences.newsShowThumbnails,
                                        onClick = { onNavigateUrl(article.url) },
                                        onLongClick = { selectedArticleForMenu = article }
                                    )
                                } else {
                                    CompactNewsCard(
                                        article = article,
                                        showThumbnail = preferences.newsShowThumbnails,
                                        onClick = { onNavigateUrl(article.url) },
                                        onLongClick = { selectedArticleForMenu = article }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Clean Minimalist Private Mode View
                item(key = "incognito_details") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(52.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            text = strings.privateBrowsingMode,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "History, cookies, and tracker stats aren’t saved in Private tabs.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }

            item(key = "bottom_breathing_space") {
                Spacer(Modifier.height(14.dp))
            }
        }
        }
    }

    if (showAddDialog) {
        AddOrEditShortcutDialog(
            isEditing = false,
            onDismiss = { showAddDialog = false },
            onSave = { title, url ->
                onAddSpeedDial(title, url)
                showAddDialog = false
            }
        )
    }

    renamingBookmark?.let { target ->
        AddOrEditShortcutDialog(
            initialTitle = target.title,
            initialUrl = target.url,
            isEditing = true,
            onDismiss = { renamingBookmark = null },
            onSave = { title, url ->
                onUpdateSpeedDial(target, title, url)
                renamingBookmark = null
            }
        )
    }

    if (showBurnConfirm) {
        AlertDialog(
            onDismissRequest = { showBurnConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text(strings.burnDialogTitle) },
            text = {
                Text(strings.burnDialogMessage)
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBurnConfirm = false
                        onBurnSession()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_burn_button")
                ) {
                    Text(strings.burnNow)
                }
            },
            dismissButton = {
                TextButton(onClick = { showBurnConfirm = false }) { Text(strings.cancel) }
            }
        )
    }

    editingBookmark?.let { target ->
        AlertDialog(
            onDismissRequest = { editingBookmark = null },
            title = { Text(target.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = target.url,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedButton(
                        onClick = {
                            renamingBookmark = target
                            editingBookmark = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Edit Shortcut")
                    }
                    OutlinedButton(
                        onClick = {
                            onOpenInNewTab(target.url, false)
                            editingBookmark = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open in New Tab")
                    }
                    OutlinedButton(
                        onClick = {
                            onOpenInNewTab(target.url, true)
                            editingBookmark = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open in Private")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteSpeedDial(target.id)
                        editingBookmark = null
                    }
                ) {
                    Text("Remove Pin", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingBookmark = null }) { Text("Close") }
            }
        )
    }

    selectedMostVisited?.let { site ->
        val alreadyPinned = speedDials.any {
            it.url.equals(site.url, ignoreCase = true) ||
                runCatching { Uri.parse(it.url).host?.removePrefix("www.") }.getOrNull().equals(site.host, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { selectedMostVisited = null },
            title = { Text(site.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = site.host,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Button(
                        onClick = {
                            onPinMostVisited(site)
                            selectedMostVisited = null
                        },
                        enabled = !alreadyPinned,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("most_visited_pin_action")
                    ) {
                        Icon(Icons.Rounded.PushPin, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (alreadyPinned) "Already in Pinned Favorites" else "Pin to Favorites")
                    }
                    OutlinedButton(
                        onClick = {
                            onOpenInNewTab(site.url, false)
                            selectedMostVisited = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open in New Tab")
                    }
                    OutlinedButton(
                        onClick = {
                            onOpenInNewTab(site.url, true)
                            selectedMostVisited = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open in Private")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDismissMostVisited(site.host)
                        selectedMostVisited = null
                    },
                    modifier = Modifier.testTag("most_visited_dismiss_action")
                ) {
                    Text("Dismiss", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { selectedMostVisited = null }) { Text("Cancel") }
            }
        )
    }

    selectedArticleForMenu?.let { article ->
        AlertDialog(
            onDismissRequest = { selectedArticleForMenu = null },
            title = { Text(article.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = article.source,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedButton(
                        onClick = {
                            onOpenInNewTab(article.url, false)
                            selectedArticleForMenu = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open in New Tab")
                    }
                    OutlinedButton(
                        onClick = {
                            onOpenInNewTab(article.url, true)
                            selectedArticleForMenu = null
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.VisibilityOff, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open in Private")
                    }
                    OutlinedButton(
                        onClick = {
                            onMuteNewsSource(article.source)
                            selectedArticleForMenu = null
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("news_article_mute_source")
                    ) {
                        Icon(Icons.Rounded.Block, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Mute ${article.source}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedArticleForMenu = null }) { Text("Close") }
            }
        )
    }
}

@Composable
private fun ModePillItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        animationSpec = tween(140),
        label = "mode_pill_bg_$tag"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(140),
        label = "mode_pill_fg_$tag"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = Modifier.testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = contentColor
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MostVisitedTile(
    site: MostVisitedSite,
    tileShape: com.fevro.browser.data.ShortcutTileShape,
    tileStyle: com.fevro.browser.data.ShortcutTileStyle,
    showLabel: Boolean,
    hasWallpaper: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val resolvedShape = resolveShortcutTileShape(tileShape)
    val (bgColor, borderStroke) = resolveShortcutTileContainerColors(
        style = tileStyle,
        isDark = isDark,
        hasWallpaper = hasWallpaper
    )
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = modifier
            .width(62.dp)
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("most_visited_${site.host}")
    ) {
        Surface(
            shape = resolvedShape,
            color = bgColor,
            border = borderStroke,
            shadowElevation = if (isDark || tileStyle != com.fevro.browser.data.ShortcutTileStyle.SURFACE) 0.dp else 1.5.dp,
            modifier = Modifier.size(44.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                FavoriteSiteIcon(
                    title = site.title,
                    url = site.url,
                    size = 24.dp,
                    showOuterBubble = false
                )
            }
        }
        if (showLabel) {
            Text(
                text = site.title,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SpeedDialTile(
    bookmark: BookmarkEntity,
    tileShape: com.fevro.browser.data.ShortcutTileShape,
    tileStyle: com.fevro.browser.data.ShortcutTileStyle,
    showLabel: Boolean,
    hasWallpaper: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val resolvedShape = resolveShortcutTileShape(tileShape)
    val (bgColor, borderStroke) = resolveShortcutTileContainerColors(
        style = tileStyle,
        isDark = isDark,
        hasWallpaper = hasWallpaper
    )
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 5.dp, horizontal = 4.dp)
            .testTag("speed_dial_${bookmark.id}"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            shape = resolvedShape,
            color = bgColor,
            border = borderStroke,
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                FavoriteSiteIcon(
                    title = bookmark.title,
                    url = bookmark.url,
                    size = 24.dp,
                    showOuterBubble = false
                )
            }
        }
        if (showLabel) {
            Text(
                text = bookmark.title,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AddFavoriteGridTile(
    tileShape: com.fevro.browser.data.ShortcutTileShape,
    tileStyle: com.fevro.browser.data.ShortcutTileStyle,
    showLabel: Boolean,
    hasWallpaper: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val resolvedShape = resolveShortcutTileShape(tileShape)
    val (bgColor, borderStroke) = resolveShortcutTileContainerColors(
        style = if (tileStyle == com.fevro.browser.data.ShortcutTileStyle.MINIMAL) {
            com.fevro.browser.data.ShortcutTileStyle.GLASS
        } else tileStyle,
        isDark = isDark,
        hasWallpaper = hasWallpaper
    )
    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick)
            .padding(vertical = 5.dp, horizontal = 4.dp)
            .testTag("speed_dial_add_grid_tile"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Surface(
            shape = resolvedShape,
            color = bgColor,
            border = borderStroke,
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = "Pin new favorite",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
        if (showLabel) {
            Text(
                text = "Add",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun AddSpeedDialDialog(
    onDismiss: () -> Unit,
    onSave: (title: String, url: String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Pinned Favorite") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL (e.g. wikipedia.org)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.ifBlank { url }, url) },
                enabled = url.isNotBlank()
            ) {
                Text("Pin")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun DelayedDefaultBrowserBanner(
    onSetDefault: () -> Unit,
    onDismiss: () -> Unit,
    onAutoDismiss: () -> Unit = onDismiss,
    onShown: () -> Unit = {}
) {
    LaunchedEffect(Unit) {
        onShown()
        kotlinx.coroutines.delay(com.fevro.browser.viewmodel.DefaultBrowserPromptPolicy.AUTO_DISMISS_MS)
        onAutoDismiss()
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(0.85.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("start_delayed_default_browser_banner")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Public,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(19.dp)
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Make Fevro your default browser",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Open links faster with built-in protection",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            TextButton(
                onClick = onSetDefault,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("start_delayed_default_set_button")
            ) {
                Text(
                    text = "Set",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("start_delayed_default_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss default browser suggestion",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

