package com.fevro.browser.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.SiteNoteItem
import com.fevro.browser.engine.CommandActionId
import com.fevro.browser.engine.CommandItemCategory
import com.fevro.browser.engine.CommandPaletteEngine
import com.fevro.browser.engine.CommandPaletteItem
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.viewmodel.TabSession

@Composable
fun CommandPaletteOverlay(
    tabs: List<TabSession>,
    activeTabId: String,
    isLivePage: Boolean,
    isSplitScreenActive: Boolean,
    bookmarks: List<BookmarkEntity>,
    siteNotes: List<SiteNoteItem>,
    onSelectItem: (CommandPaletteItem) -> Unit,
    onClose: () -> Unit
) {
    BackHandler { onClose() }

    var query by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<CommandItemCategory?>(null) }
    val focusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        runCatching { focusRequester.requestFocus() }
    }

    val items = remember(
        query,
        tabs,
        activeTabId,
        isLivePage,
        isSplitScreenActive,
        bookmarks,
        siteNotes,
        selectedCategory
    ) {
        CommandPaletteEngine.search(
            query = query,
            tabs = tabs,
            activeTabId = activeTabId,
            isLivePage = isLivePage,
            isSplitScreenActive = isSplitScreenActive,
            bookmarks = bookmarks,
            siteNotes = siteNotes,
            categoryFilter = selectedCategory
        )
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(onClick = onClose)
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            shadowElevation = 18.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .clickable(enabled = false) {}
                .testTag("command_palette_sheet")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Search Bar Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Box(modifier = Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                text = "Commands, tabs, bookmarks, math, !bangs…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = query,
                            onValueChange = { query = it },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                color = MaterialTheme.colorScheme.onSurface
                            ),
                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                            keyboardActions = KeyboardActions(
                                onGo = { items.firstOrNull()?.let(onSelectItem) }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester)
                                .testTag("command_palette_input")
                        )
                    }
                    if (query.isNotEmpty()) {
                        IconButton(
                            onClick = { query = "" },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Clear", modifier = Modifier.size(18.dp))
                        }
                    } else {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("command_palette_close")
                        ) {
                            Icon(Icons.Filled.Close, contentDescription = "Close", modifier = Modifier.size(18.dp))
                        }
                    }
                }

                // Category Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("All") }
                    )
                    FilterChip(
                        selected = selectedCategory == CommandItemCategory.ACTION,
                        onClick = { selectedCategory = CommandItemCategory.ACTION },
                        label = { Text("Actions") }
                    )
                    FilterChip(
                        selected = selectedCategory == CommandItemCategory.OPEN_TAB,
                        onClick = { selectedCategory = CommandItemCategory.OPEN_TAB },
                        label = { Text("Tabs") }
                    )
                    FilterChip(
                        selected = selectedCategory == CommandItemCategory.BOOKMARK,
                        onClick = { selectedCategory = CommandItemCategory.BOOKMARK },
                        label = { Text("Bookmarks") }
                    )
                    FilterChip(
                        selected = selectedCategory == CommandItemCategory.SITE_NOTE,
                        onClick = { selectedCategory = CommandItemCategory.SITE_NOTE },
                        label = { Text("Notes") }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                if (items.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 36.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No matching commands",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false),
                        contentPadding = PaddingValues(vertical = 6.dp)
                    ) {
                        items(items, key = { it.id }) { item ->
                            CommandPaletteRow(
                                item = item,
                                onClick = { onSelectItem(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CommandPaletteRow(
    item: CommandPaletteItem,
    onClick: () -> Unit
) {
    val icon = iconForCommand(item)
    val accent = when {
        item.category == CommandItemCategory.INSTANT -> ShieldEmerald
        item.actionId == CommandActionId.BURN_SESSION -> MaterialTheme.colorScheme.error
        item.category == CommandItemCategory.ACTION -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag("cmd_item_${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(accent.copy(alpha = 0.12f))
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (item.subtitle.isNotBlank()) {
                Text(
                    text = item.subtitle,
                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (item.badge.isNotBlank()) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceVariant
            ) {
                Text(
                    text = item.badge,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }
    }
}

private fun iconForCommand(item: CommandPaletteItem): ImageVector = when (item.category) {
    CommandItemCategory.INSTANT -> if (item.mathAnswer != null) Icons.Filled.Calculate else Icons.Filled.Search
    CommandItemCategory.OPEN_TAB -> Icons.Filled.Tab
    CommandItemCategory.BOOKMARK -> Icons.Filled.Bookmark
    CommandItemCategory.SITE_NOTE -> Icons.Filled.EditNote
    CommandItemCategory.ACTION -> when (item.actionId) {
        CommandActionId.TOGGLE_SPLIT_SCREEN -> Icons.Filled.ViewAgenda
        CommandActionId.NEW_TAB -> Icons.Filled.Add
        CommandActionId.NEW_INCOGNITO -> Icons.Filled.VisibilityOff
        CommandActionId.SITE_NOTES -> Icons.Filled.EditNote
        CommandActionId.CLIP_PAGE_SELECTION -> Icons.Filled.ContentCut
        CommandActionId.ELEMENT_ZAPPER -> Icons.Filled.Block
        CommandActionId.PAGE_MEDIA -> Icons.Filled.PermMedia
        CommandActionId.DEV_TOOLS -> Icons.Filled.Terminal
        CommandActionId.READER_MODE -> Icons.Filled.Article
        CommandActionId.SAVE_ARCHIVE -> Icons.Filled.SaveAlt
        CommandActionId.FIND_IN_PAGE -> Icons.Filled.FindInPage
        CommandActionId.TOGGLE_DESKTOP -> Icons.Filled.DesktopWindows
        CommandActionId.TOGGLE_MUTE -> Icons.Filled.VolumeOff
        CommandActionId.TOGGLE_EYE_CARE -> Icons.Filled.Bedtime
        CommandActionId.QR_SHARE -> Icons.Filled.QrCode2
        CommandActionId.PAGE_SNAPSHOT -> Icons.Filled.PhotoCamera
        CommandActionId.USER_SCRIPTS -> Icons.Filled.Code
        CommandActionId.READING_LIST -> Icons.Filled.MenuBook
        CommandActionId.DOWNLOADS -> Icons.Filled.Download
        CommandActionId.PASSWORDS -> Icons.Filled.Key
        CommandActionId.SETTINGS -> Icons.Filled.Settings
        CommandActionId.BURN_SESSION -> Icons.Filled.LocalFireDepartment
        CommandActionId.AUTO_SCROLL -> Icons.Filled.UnfoldMore
        CommandActionId.HIBERNATE_IDLE_TABS -> Icons.Filled.Memory
        null -> Icons.Filled.Bolt
    }
}
