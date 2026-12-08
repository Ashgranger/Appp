package com.fevro.browser.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.RssFeed
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.NewsCardStyle
import com.fevro.browser.data.NewsFeedSourceEntity
import com.fevro.browser.engine.NewsCategory
import com.fevro.browser.engine.SwiftShieldEngine
import com.fevro.browser.ui.theme.MonoCodeStyle

private enum class NewsManagerTab(val label: String, val icon: ImageVector) {
    SOURCES("Sources", Icons.Rounded.RssFeed),
    TOPICS("Topics", Icons.Rounded.Tune),
    FILTERS("Filters", Icons.Rounded.FilterAlt)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NewsFeedManagerScreen(
    preferences: BrowserPreferencesState,
    sources: List<NewsFeedSourceEntity>,
    isLoadingNews: Boolean,
    isProbingFeed: Boolean,
    probeError: String?,
    onToggleShowNews: (Boolean) -> Unit,
    onToggleSource: (id: String, enabled: Boolean) -> Unit,
    onAddCustomFeed: (url: String, customTitle: String, category: NewsCategory, onAdded: () -> Unit) -> Unit,
    onClearProbeError: () -> Unit,
    onDeleteCustomFeed: (id: String) -> Unit,
    onToggleCategoryEnabled: (NewsCategory, Boolean) -> Unit,
    onSelectCardStyle: (NewsCardStyle) -> Unit,
    onToggleShowThumbnails: (Boolean) -> Unit,
    onMuteSource: (String) -> Unit,
    onUnmuteSource: (String) -> Unit,
    onAddMutedKeyword: (String) -> Unit,
    onRemoveMutedKeyword: (String) -> Unit,
    onRefreshNow: () -> Unit,
    onResetDefaults: () -> Unit,
    onClose: () -> Unit
) {
    var activeTab by remember { mutableStateOf(NewsManagerTab.SOURCES) }
    var searchQuery by remember { mutableStateOf("") }
    var showAddFeedDialog by remember { mutableStateOf(false) }
    var showResetConfirm by remember { mutableStateOf(false) }
    var newKeywordInput by remember { mutableStateOf("") }
    var newMutedSourceInput by remember { mutableStateOf("") }

    val activeSourcesCount = remember(sources) { sources.count { it.isEnabled } }
    val enabledTopicsCount = remember(preferences.newsDisabledCategories, sources) {
        val hasCustom = sources.any { it.isEnabled && it.categoryName == NewsCategory.CUSTOM.name }
        NewsCategory.entries.count { cat ->
            if (cat == NewsCategory.CUSTOM) hasCustom && cat.name !in preferences.newsDisabledCategories
            else cat.name !in preferences.newsDisabledCategories
        }
    }
    val customSources = remember(sources, searchQuery) {
        val q = searchQuery.trim().lowercase()
        sources.filter { src ->
            !src.isBuiltIn && (q.isBlank() || src.name.lowercase().contains(q) || src.feedUrl.lowercase().contains(q))
        }
    }
    val curatedByCategory = remember(sources, searchQuery) {
        val q = searchQuery.trim().lowercase()
        val builtIns = sources.filter { src ->
            src.isBuiltIn && (
                q.isBlank() ||
                    src.name.lowercase().contains(q) ||
                    src.feedUrl.lowercase().contains(q) ||
                    NewsCategory.fromNameOrDefault(src.categoryName).label.lowercase().contains(q)
                )
        }
        NewsCategory.entries
            .filter { it != NewsCategory.CUSTOM }
            .mapNotNull { cat ->
                val list = builtIns.filter { it.categoryName == cat.name }
                if (list.isEmpty()) null else cat to list
            }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "News Feed Manager",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onClose,
                        modifier = Modifier.testTag("news_manager_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = onRefreshNow,
                        enabled = preferences.startPageShowNews && !isLoadingNews,
                        modifier = Modifier.testTag("news_manager_refresh_button")
                    ) {
                        if (isLoadingNews) {
                            CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh news feeds"
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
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
                    .widthIn(max = 640.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Master Status Card
                item(key = "master_status_card") {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Newspaper,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Start Page News Feed",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = if (preferences.startPageShowNews) {
                                        "$activeSourcesCount active sources · $enabledTopicsCount topics"
                                    } else {
                                        "Hidden on Start Page"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = preferences.startPageShowNews,
                                onCheckedChange = onToggleShowNews,
                                modifier = Modifier.testTag("news_manager_master_switch")
                            )
                        }
                    }
                }

                // Segmented Navigation Strip
                item(key = "manager_tab_strip") {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NewsManagerTab.entries.forEach { tab ->
                                val selected = activeTab == tab
                                val bg by animateColorAsState(
                                    targetValue = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    animationSpec = tween(160),
                                    label = "news_mgr_tab_bg_${tab.name}"
                                )
                                val fg by animateColorAsState(
                                    targetValue = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    animationSpec = tween(160),
                                    label = "news_mgr_tab_fg_${tab.name}"
                                )
                                Surface(
                                    onClick = { activeTab = tab },
                                    shape = RoundedCornerShape(50),
                                    color = bg,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxSize()
                                        .testTag("news_manager_tab_${tab.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxSize(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)
                                    ) {
                                        Icon(
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                            tint = fg,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = tab.label,
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = fg,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                when (activeTab) {
                    NewsManagerTab.SOURCES -> {
                        // Add Custom RSS/Atom Feed Action
                        item(key = "add_custom_feed_cta") {
                            Surface(
                                onClick = {
                                    onClearProbeError()
                                    showAddFeedDialog = true
                                },
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("news_manager_add_rss_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "Add RSS or Atom Feed",
                                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Follow any blog, publication, or public feed URL",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        // Source Search Field
                        item(key = "sources_search_field") {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("Search news sources or topics...") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(onClick = { searchQuery = "" }) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                                        }
                                    }
                                },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("news_manager_search_input")
                            )
                        }

                        // Custom RSS Feeds Section
                        if (customSources.isNotEmpty()) {
                            item(key = "custom_feeds_header") {
                                ManagerSectionLabel(
                                    title = "My Custom Feeds",
                                    count = customSources.size
                                )
                            }
                            items(customSources, key = { it.id }) { source ->
                                NewsSourceRowCard(
                                    source = source,
                                    onToggle = { enabled -> onToggleSource(source.id, enabled) },
                                    onDelete = { onDeleteCustomFeed(source.id) }
                                )
                            }
                        }

                        // Curated Directory Grouped by Topic
                        curatedByCategory.forEach { (category, categorySources) ->
                            item(key = "curated_header_${category.name}") {
                                ManagerSectionLabel(
                                    title = category.label,
                                    count = categorySources.count { it.isEnabled },
                                    total = categorySources.size
                                )
                            }
                            items(categorySources, key = { it.id }) { source ->
                                NewsSourceRowCard(
                                    source = source,
                                    onToggle = { enabled -> onToggleSource(source.id, enabled) },
                                    onDelete = null
                                )
                            }
                        }

                        if (customSources.isEmpty() && curatedByCategory.isEmpty()) {
                            item(key = "no_source_matches") {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = "No news sources match \"$searchQuery\".",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    NewsManagerTab.TOPICS -> {
                        item(key = "topics_section_title") {
                            ManagerSectionLabel(
                                title = "Visible Start Page Topics",
                                count = enabledTopicsCount
                            )
                        }
                        item(key = "topics_card") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    val visibleCategories = NewsCategory.entries.filter { cat ->
                                        cat != NewsCategory.CUSTOM || sources.any { it.categoryName == NewsCategory.CUSTOM.name }
                                    }
                                    visibleCategories.forEachIndexed { idx, category ->
                                        val isEnabled = category.name !in preferences.newsDisabledCategories
                                        val activeInTopic = sources.count { it.isEnabled && it.categoryName == category.name }
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 16.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = category.label,
                                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                                Text(
                                                    text = if (activeInTopic > 0) {
                                                        "$activeInTopic active source${if (activeInTopic == 1) "" else "s"}"
                                                    } else {
                                                        "Uses built-in headlines"
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Switch(
                                                checked = isEnabled,
                                                onCheckedChange = { onToggleCategoryEnabled(category, it) },
                                                modifier = Modifier.testTag("news_topic_toggle_${category.name.lowercase()}")
                                            )
                                        }
                                        if (idx < visibleCategories.lastIndex) {
                                            HorizontalDivider(
                                                thickness = 0.5.dp,
                                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
                                                modifier = Modifier.padding(horizontal = 16.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item(key = "layout_section_title") {
                            ManagerSectionLabel(title = "Card Style & Media")
                        }
                        item(key = "layout_card") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "Feed Layout",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        NewsCardStyle.entries.forEach { style ->
                                            val selected = preferences.newsCardStyle == style
                                            Surface(
                                                onClick = { onSelectCardStyle(style) },
                                                shape = RoundedCornerShape(14.dp),
                                                color = if (selected) {
                                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerLow
                                                },
                                                border = BorderStroke(
                                                    width = if (selected) 1.5.dp else 0.75.dp,
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.primary
                                                    } else {
                                                        MaterialTheme.colorScheme.outlineVariant
                                                    }
                                                ),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("news_style_${style.name.lowercase()}")
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = style.label,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                        color = MaterialTheme.colorScheme.onSurface
                                                    )
                                                    Text(
                                                        text = style.subtitle,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    HorizontalDivider(
                                        thickness = 0.5.dp,
                                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Show Article Thumbnails",
                                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium),
                                                color = MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "Turn off for a faster, text-only feed that saves data",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(
                                            checked = preferences.newsShowThumbnails,
                                            onCheckedChange = onToggleShowThumbnails,
                                            modifier = Modifier.testTag("news_thumbnails_switch")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    NewsManagerTab.FILTERS -> {
                        // Muted Keywords Card
                        item(key = "muted_keywords_card") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Muted Keywords",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Hide any story whose title or summary matches these words.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = newKeywordInput,
                                            onValueChange = { newKeywordInput = it },
                                            placeholder = { Text("e.g. spoilers, politics") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(
                                                onDone = {
                                                    if (newKeywordInput.trim().length >= 2) {
                                                        onAddMutedKeyword(newKeywordInput)
                                                        newKeywordInput = ""
                                                    }
                                                }
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("news_mute_keyword_input")
                                        )
                                        Button(
                                            onClick = {
                                                onAddMutedKeyword(newKeywordInput)
                                                newKeywordInput = ""
                                            },
                                            enabled = newKeywordInput.trim().length >= 2,
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .height(52.dp)
                                                .testTag("news_mute_keyword_add_button")
                                        ) {
                                            Text("Mute")
                                        }
                                    }
                                    if (preferences.newsMutedKeywords.isEmpty()) {
                                        Text(
                                            text = "No muted keywords yet.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                        )
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            preferences.newsMutedKeywords.sorted().forEach { kw ->
                                                InputChip(
                                                    selected = false,
                                                    onClick = { onRemoveMutedKeyword(kw) },
                                                    label = { Text(kw) },
                                                    trailingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = "Remove keyword $kw",
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("news_muted_kw_$kw")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Muted Publishers Card
                        item(key = "muted_sources_card") {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Muted Publishers",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Block stories from specific publishers. You can also long-press any article on the Start Page to mute its source.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = newMutedSourceInput,
                                            onValueChange = { newMutedSourceInput = it },
                                            placeholder = { Text("Publisher name") },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(
                                                onDone = {
                                                    if (newMutedSourceInput.isNotBlank()) {
                                                        onMuteSource(newMutedSourceInput)
                                                        newMutedSourceInput = ""
                                                    }
                                                }
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("news_mute_source_input")
                                        )
                                        Button(
                                            onClick = {
                                                onMuteSource(newMutedSourceInput)
                                                newMutedSourceInput = ""
                                            },
                                            enabled = newMutedSourceInput.isNotBlank(),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .height(52.dp)
                                                .testTag("news_mute_source_add_button")
                                        ) {
                                            Text("Mute")
                                        }
                                    }
                                    if (preferences.newsMutedSources.isEmpty()) {
                                        Text(
                                            text = "No muted publishers.",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                        )
                                    } else {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            preferences.newsMutedSources.sorted().forEach { src ->
                                                InputChip(
                                                    selected = false,
                                                    onClick = { onUnmuteSource(src) },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Block,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    },
                                                    label = { Text(src) },
                                                    trailingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Close,
                                                            contentDescription = "Unmute $src",
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    },
                                                    modifier = Modifier.testTag("news_muted_source_$src")
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Reset Button
                        item(key = "reset_news_defaults") {
                            OutlinedButton(
                                onClick = { showResetConfirm = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("news_manager_reset_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.RestartAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Reset News Feed to Defaults")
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

    if (showAddFeedDialog) {
        AddCustomNewsFeedDialog(
            isProbing = isProbingFeed,
            errorMessage = probeError,
            onDismiss = {
                if (!isProbingFeed) {
                    onClearProbeError()
                    showAddFeedDialog = false
                }
            },
            onSubmit = { url, title, category ->
                onAddCustomFeed(url, title, category) {
                    showAddFeedDialog = false
                }
            }
        )
    }

    if (showResetConfirm) {
        AlertDialog(
            onDismissRequest = { showResetConfirm = false },
            title = { Text("Reset News Feed?") },
            text = {
                Text("This restores the default curated sources, re-enables all topics, removes custom RSS feeds, and clears muted keywords and publishers.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showResetConfirm = false
                        onResetDefaults()
                    },
                    modifier = Modifier.testTag("news_manager_reset_confirm")
                ) {
                    Text("Reset")
                }
            },
            dismissButton = {
                TextButton(onClick = { showResetConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ManagerSectionLabel(
    title: String,
    count: Int? = null,
    total: Int? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.primary
        )
        if (count != null) {
            Text(
                text = if (total != null) "$count / $total active" else "$count",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun NewsSourceRowCard(
    source: NewsFeedSourceEntity,
    onToggle: (Boolean) -> Unit,
    onDelete: (() -> Unit)?
) {
    val host = remember(source.feedUrl) {
        SwiftShieldEngine.normalizeHost(source.feedUrl).ifBlank { source.feedUrl }
    }
    val categoryLabel = remember(source.categoryName) {
        NewsCategory.fromNameOrDefault(source.categoryName).label
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 0.75.dp,
            color = if (source.isEnabled) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 10.dp, top = 11.dp, bottom = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (source.isEnabled) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        }
                    )
            ) {
                Icon(
                    imageVector = Icons.Rounded.RssFeed,
                    contentDescription = null,
                    tint = if (source.isEnabled) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = source.name,
                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = host,
                        style = MonoCodeStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (!source.isBuiltIn) {
                        Text(
                            text = "• $categoryLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1
                        )
                    }
                    if (source.lastArticleCount > 0) {
                        Text(
                            text = "• ${source.lastArticleCount} stories",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                            maxLines = 1
                        )
                    }
                }
            }

            if (onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("news_source_delete_${source.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "Delete ${source.name}",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Switch(
                checked = source.isEnabled,
                onCheckedChange = onToggle,
                modifier = Modifier.testTag("news_source_switch_${source.id}")
            )
        }
    }
}

@Composable
private fun AddCustomNewsFeedDialog(
    isProbing: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onSubmit: (url: String, title: String, category: NewsCategory) -> Unit
) {
    var feedUrl by remember { mutableStateOf("") }
    var customTitle by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(NewsCategory.CUSTOM) }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.RssFeed,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Add RSS / Atom Feed") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = feedUrl,
                    onValueChange = { feedUrl = it },
                    label = { Text("Feed URL") },
                    placeholder = { Text("https://example.com/feed.xml") },
                    singleLine = true,
                    enabled = !isProbing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_rss_url_input")
                )
                OutlinedTextField(
                    value = customTitle,
                    onValueChange = { customTitle = it },
                    label = { Text("Name (optional)") },
                    placeholder = { Text("Auto-detected from feed") },
                    singleLine = true,
                    enabled = !isProbing,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_rss_title_input")
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Topic",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val orderedCategories = listOf(NewsCategory.CUSTOM) +
                            NewsCategory.entries.filter { it != NewsCategory.CUSTOM }
                        orderedCategories.forEach { cat ->
                            FilterChip(
                                selected = selectedCategory == cat,
                                onClick = { if (!isProbing) selectedCategory = cat },
                                label = { Text(cat.label) },
                                modifier = Modifier.testTag("add_rss_cat_${cat.name.lowercase()}")
                            )
                        }
                    }
                }
                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(feedUrl, customTitle, selectedCategory) },
                enabled = feedUrl.isNotBlank() && !isProbing,
                modifier = Modifier.testTag("add_rss_submit_button")
            ) {
                if (isProbing) {
                    CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Verifying...")
                } else {
                    Text("Verify & Add")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isProbing
            ) {
                Text("Cancel")
            }
        }
    )
}
