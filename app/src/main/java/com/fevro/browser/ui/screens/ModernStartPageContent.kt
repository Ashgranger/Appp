package com.fevro.browser.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest
import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.NewsCardStyle
import com.fevro.browser.engine.NewsArticle
import com.fevro.browser.engine.NewsCategory
import com.fevro.browser.engine.NewsFeedService
import com.fevro.browser.localization.AppStrings
import com.fevro.browser.ui.components.CircularBrandSiteIcon
import com.fevro.browser.ui.components.FeaturedNewsCard
import com.fevro.browser.ui.components.NewsErrorCard
import com.fevro.browser.ui.components.NewsLoadingPlaceholder
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.viewmodel.MostVisitedSite

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ModernStartPageContent(
    listState: LazyListState,
    topStatusInset: Dp,
    isDarkTheme: Boolean,
    hasWallpaper: Boolean,
    isIncognito: Boolean,
    showTopModeBar: Boolean,
    strings: AppStrings,
    preferences: BrowserPreferencesState,
    activeSearchEngineName: String,
    clipboardUrl: String?,
    mostVisitedSites: List<MostVisitedSite>,
    speedDials: List<BookmarkEntity>,
    selectedNewsCategory: NewsCategory,
    enabledNewsCategories: List<NewsCategory>,
    newsArticles: List<NewsArticle>,
    isLoadingNews: Boolean,
    newsError: String?,
    isOnline: Boolean,
    showDelayedDefaultBrowserPrompt: Boolean = false,
    onRequestSetDefaultBrowser: () -> Unit = {},
    onDismissDefaultBrowserPrompt: () -> Unit = {},
    onAutoDismissDefaultBrowserPrompt: () -> Unit = {},
    onDefaultBrowserPromptShown: () -> Unit = {},
    onSwitchMode: (Boolean) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenOmnibox: () -> Unit,
    onOpenQrScanner: () -> Unit,
    onVoiceSearch: () -> Unit,
    onConsumeClipboardUrl: (String) -> Unit,
    onDismissClipboardLocally: () -> Unit,
    onNavigateUrl: (String) -> Unit,
    onSelectMostVisited: (MostVisitedSite) -> Unit,
    onSelectSpeedDialForEdit: (BookmarkEntity) -> Unit,
    onAddSpeedDialClick: () -> Unit,
    onSelectNewsCategory: (NewsCategory) -> Unit,
    onOpenNewsFeedManager: () -> Unit,
    onRefreshNews: () -> Unit,
    onOpenNetworkSettings: () -> Unit,
    onSelectArticleForMenu: (NewsArticle) -> Unit
) {
    val activePillBg = if (isDarkTheme) Color(0xFFE4EAF3) else Color(0xFFE4EBF3)
    val activePillFg = Color(0xFF141820)
    val searchPillBg = when {
        isDarkTheme && hasWallpaper -> Color(0xFF161C28).copy(alpha = 0.80f)
        isDarkTheme -> Color(0xFF181D27)
        hasWallpaper -> Color.White.copy(alpha = 0.90f)
        else -> Color(0xFFF3F6FA)
    }
    val searchPillBorder = if (isDarkTheme) {
        Color.White.copy(alpha = 0.10f)
    } else {
        Color(0xFFCFD8E5).copy(alpha = 0.7f)
    }
    val cardBg = when {
        isDarkTheme && hasWallpaper -> Color(0xFF161C28).copy(alpha = 0.78f)
        isDarkTheme -> Color(0xFF161B24)
        hasWallpaper -> Color.White.copy(alpha = 0.92f)
        else -> Color.White
    }
    val cardBorder = if (isDarkTheme) {
        Color.White.copy(alpha = 0.08f)
    } else {
        Color(0xFFE2E8F0)
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 640.dp),
        contentPadding = PaddingValues(
            start = 20.dp,
            end = 20.dp,
            top = topStatusInset + 10.dp,
            bottom = 16.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // 1. Top Pill Mode Switcher + Outlined Settings Gear
        if (showTopModeBar) {
            item(key = "modern_top_mode_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (isDarkTheme) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.75f),
                        border = BorderStroke(
                            width = 0.85.dp,
                            color = if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color(0xFFD5DDE8)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ModernModePillItem(
                                icon = Icons.Rounded.Explore,
                                label = strings.browseMode,
                                selected = !isIncognito,
                                activeBg = activePillBg,
                                activeFg = activePillFg,
                                onClick = { if (isIncognito) onSwitchMode(false) },
                                tag = "start_mode_standard"
                            )
                            ModernModePillItem(
                                icon = Icons.Rounded.VisibilityOff,
                                label = strings.privateMode,
                                selected = isIncognito,
                                activeBg = activePillBg,
                                activeFg = activePillFg,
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
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Browser settings",
                            tint = if (isDarkTheme) Color.White.copy(alpha = 0.72f) else Color(0xFF3A4454),
                            modifier = Modifier.size(23.dp)
                        )
                    }
                }
            }
        }

        // 2. Elevated Frosted Search Pill with Engine Name + QR Scanner + Voice Search
        item(key = "modern_search_capsule") {
            Spacer(Modifier.height(if (showTopModeBar) 2.dp else 10.dp))
            Surface(
                onClick = onOpenOmnibox,
                shape = RoundedCornerShape(28.dp),
                color = searchPillBg,
                border = BorderStroke(0.9.dp, searchPillBorder),
                shadowElevation = if (isDarkTheme) 0.dp else 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("start_compact_search_button")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(start = 18.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (isIncognito) Icons.Rounded.VisibilityOff else Icons.Rounded.Search,
                        contentDescription = "Search or enter URL",
                        tint = if (isDarkTheme) Color.White.copy(alpha = 0.6f) else Color(0xFF64748B),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.size(12.dp))
                    Text(
                        text = if (isIncognito) strings.privateSearchOrUrl else strings.searchOrEnterWebsite,
                        style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Normal),
                        color = if (isDarkTheme) Color.White.copy(alpha = 0.62f) else Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = activeSearchEngineName,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (isDarkTheme) Color.White.copy(alpha = 0.48f) else Color(0xFF7B8798),
                        maxLines = 1,
                        modifier = Modifier.padding(end = 2.dp)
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
                            tint = if (isDarkTheme) Color.White.copy(alpha = 0.72f) else Color(0xFF475569),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    IconButton(
                        onClick = onVoiceSearch,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("start_voice_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Voice search",
                            tint = if (isDarkTheme) Color.White.copy(alpha = 0.72f) else Color(0xFF475569),
                            modifier = Modifier.size(21.dp)
                        )
                    }
                }
            }
        }

        // Delayed, dismissible default browser banner (never shown at first launch)
        if (showDelayedDefaultBrowserPrompt && !isIncognito && clipboardUrl == null) {
            item(key = "modern_delayed_default_browser_banner") {
                DelayedDefaultBrowserBanner(
                    onSetDefault = onRequestSetDefaultBrowser,
                    onDismiss = onDismissDefaultBrowserPrompt,
                    onAutoDismiss = onAutoDismissDefaultBrowserPrompt,
                    onShown = onDefaultBrowserPromptShown
                )
            }
        }

        // Optional One-Time Clipboard Link Pill
        if (clipboardUrl != null) {
            item(key = "modern_clipboard_banner") {
                Surface(
                    onClick = {
                        onDismissClipboardLocally()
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
                        modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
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
                                onDismissClipboardLocally()
                                onConsumeClipboardUrl(clipboardUrl)
                            },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("start_clipboard_dismiss")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Dismiss copied link",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        if (!isIncognito) {
            // 3. Most Visited Horizontal Slider (sorted most used to least used)
            if (preferences.startPageShowMostVisited && mostVisitedSites.isNotEmpty()) {
                item(key = "modern_top_sites_row") {
                    LazyRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .testTag("most_visited_carousel"),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp)
                    ) {
                        items(
                            items = mostVisitedSites,
                            key = { site -> site.host.ifBlank { site.url } }
                        ) { site ->
                            ModernCircularSiteTile(
                                title = site.title,
                                url = site.url,
                                isDarkTheme = isDarkTheme,
                                showLabel = preferences.showShortcutLabels,
                                onClick = { onNavigateUrl(site.url) },
                                onLongClick = { onSelectMostVisited(site) },
                                tag = "most_visited_${site.host}",
                                modifier = Modifier.width(74.dp)
                            )
                        }
                    }
                }
            }

            // 4. QUICK ACCESS Section (uppercase muted label + crisp circular icon grid)
            if (preferences.startPageShowShortcuts) {
                item(key = "modern_quick_access_header") {
                    Text(
                        text = "QUICK ACCESS",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 11.5.sp,
                            letterSpacing = 1.6.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        color = if (isDarkTheme) Color.White.copy(alpha = 0.56f) else Color(0xFF64748B),
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                val cols = preferences.speedDialColumns.coerceIn(3, 5)
                val gridEntries: List<BookmarkEntity?> = speedDials + listOf(null)
                val rows = gridEntries.chunked(cols)

                items(rows.size, key = { "modern_qa_row_$it" }) { rowIndex ->
                    val rowItems = rows[rowIndex]
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { dial ->
                            if (dial != null) {
                                ModernCircularSiteTile(
                                    title = dial.title,
                                    url = dial.url,
                                    isDarkTheme = isDarkTheme,
                                    showLabel = preferences.showShortcutLabels,
                                    onClick = { onNavigateUrl(dial.url) },
                                    onLongClick = { onSelectSpeedDialForEdit(dial) },
                                    tag = "speed_dial_${dial.id}",
                                    modifier = Modifier.weight(1f)
                                )
                            } else {
                                ModernAddShortcutTile(
                                    isDarkTheme = isDarkTheme,
                                    showLabel = preferences.showShortcutLabels,
                                    onClick = onAddSpeedDialClick,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                        repeat(cols - rowItems.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // 5. News Category Pill Strip + Manage Pill + Sleek News Cards
            if (preferences.startPageShowNews) {
                item(key = "modern_news_strip") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "NEWS",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontSize = 11.5.sp,
                                    letterSpacing = 1.6.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = if (isDarkTheme) Color.White.copy(alpha = 0.56f) else Color(0xFF64748B)
                            )
                            Surface(
                                onClick = onOpenNewsFeedManager,
                                shape = RoundedCornerShape(50),
                                color = if (isDarkTheme) Color.White.copy(alpha = 0.06f) else Color.White,
                                border = BorderStroke(
                                    0.75.dp,
                                    if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color(0xFFD7DFEA)
                                ),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("start_manage_news_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = "Manage news feeds",
                                        tint = if (isDarkTheme) Color.White.copy(alpha = 0.72f) else Color(0xFF475569),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = "Manage",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                        color = if (isDarkTheme) Color.White.copy(alpha = 0.80f) else Color(0xFF334155),
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            enabledNewsCategories.forEach { category ->
                                val selected = category == selectedNewsCategory
                                val bg by animateColorAsState(
                                    targetValue = when {
                                        selected && isDarkTheme -> activePillBg
                                        selected -> Color(0xFFE4ECF5)
                                        isDarkTheme -> Color.White.copy(alpha = 0.06f)
                                        else -> Color.White
                                    },
                                    animationSpec = tween(140),
                                    label = "modern_cat_bg_${category.name}"
                                )
                                val fg by animateColorAsState(
                                    targetValue = when {
                                        selected -> activePillFg
                                        isDarkTheme -> Color.White.copy(alpha = 0.78f)
                                        else -> Color(0xFF334155)
                                    },
                                    animationSpec = tween(140),
                                    label = "modern_cat_fg_${category.name}"
                                )
                                Surface(
                                    onClick = { onSelectNewsCategory(category) },
                                    shape = RoundedCornerShape(50),
                                    color = bg,
                                    border = if (selected) null else BorderStroke(
                                        0.75.dp,
                                        if (isDarkTheme) Color.White.copy(alpha = 0.12f) else Color(0xFFD7DFEA)
                                    ),
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("news_category_${category.name.lowercase()}")
                                ) {
                                    Text(
                                        text = category.label,
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = fg,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                when {
                    isLoadingNews && newsArticles.isEmpty() -> {
                        item(key = "modern_news_loading") {
                            NewsLoadingPlaceholder()
                        }
                    }
                    newsError != null && newsArticles.isEmpty() -> {
                        item(key = "modern_news_error") {
                            NewsErrorCard(
                                message = newsError,
                                isOnline = isOnline,
                                onRetry = onRefreshNews,
                                onOpenNetworkSettings = onOpenNetworkSettings
                            )
                        }
                    }
                    newsArticles.isNotEmpty() -> {
                        itemsIndexed(newsArticles, key = { _, article -> "modern_${article.id}" }) { idx, article ->
                            if (idx == 0 && preferences.newsCardStyle == NewsCardStyle.MAGAZINE) {
                                FeaturedNewsCard(
                                    article = article,
                                    showThumbnail = preferences.newsShowThumbnails,
                                    onClick = { onNavigateUrl(article.url) },
                                    onLongClick = { onSelectArticleForMenu(article) }
                                )
                            } else {
                                ModernNewsCard(
                                    article = article,
                                    cardBg = cardBg,
                                    cardBorder = cardBorder,
                                    isDarkTheme = isDarkTheme,
                                    showThumbnail = preferences.newsShowThumbnails,
                                    onClick = { onNavigateUrl(article.url) },
                                    onLongClick = { onSelectArticleForMenu(article) }
                                )
                            }
                        }
                    }
                }
            }
        } else {
            // Sleek Private Mode Card
            item(key = "modern_incognito_details") {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    border = BorderStroke(0.85.dp, cardBorder),
                    shadowElevation = if (isDarkTheme) 0.dp else 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VisibilityOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = strings.privateBrowsingMode,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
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
        }

        item(key = "modern_bottom_space") {
            Spacer(Modifier.height(10.dp))
        }
    }
}

@Composable
private fun ModernModePillItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    activeBg: Color,
    activeFg: Color,
    onClick: () -> Unit,
    tag: String
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) activeBg else Color.Transparent,
        animationSpec = tween(140),
        label = "modern_mode_bg_$tag"
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) activeFg else MaterialTheme.colorScheme.onSurfaceVariant,
        animationSpec = tween(140),
        label = "modern_mode_fg_$tag"
    )

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bgColor,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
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
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = contentColor,
                maxLines = 1
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ModernCircularSiteTile(
    title: String,
    url: String,
    isDarkTheme: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag(tag)
    ) {
        CircularBrandSiteIcon(
            title = title,
            url = url,
            size = 46.dp,
            isDarkTheme = isDarkTheme
        )
        if (showLabel) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = if (isDarkTheme) Color.White.copy(alpha = 0.88f) else Color(0xFF1E293B),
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
private fun ModernAddShortcutTile(
    isDarkTheme: Boolean,
    showLabel: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onClick = onClick)
            .padding(vertical = 4.dp, horizontal = 2.dp)
            .testTag("speed_dial_add_grid_tile")
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.size(46.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add quick access shortcut",
                tint = if (isDarkTheme) Color.White.copy(alpha = 0.7f) else Color(0xFF334155),
                modifier = Modifier.size(22.dp)
            )
        }
        if (showLabel) {
            Text(
                text = "Add",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal
                ),
                color = if (isDarkTheme) Color.White.copy(alpha = 0.65f) else Color(0xFF475569),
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
private fun ModernNewsCard(
    article: NewsArticle,
    cardBg: Color,
    cardBorder: Color,
    isDarkTheme: Boolean,
    showThumbnail: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val relativeTime = remember(article.publishedAtMillis) {
        NewsFeedService.formatRelativeTime(article.publishedAtMillis)
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = cardBg,
        border = BorderStroke(0.85.dp, cardBorder),
        shadowElevation = if (isDarkTheme) 0.dp else 4.dp,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("news_item_${article.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (showThumbnail && !article.imageUrl.isNullOrBlank()) {
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(article.imageUrl)
                        .crossfade(true)
                        .build(),
                    contentDescription = article.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(76.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = article.title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (isDarkTheme) Color.White.copy(alpha = 0.94f) else Color(0xFF0F172A),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${article.source}  •  $relativeTime",
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Normal),
                    color = if (isDarkTheme) Color.White.copy(alpha = 0.56f) else Color(0xFF64748B),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
