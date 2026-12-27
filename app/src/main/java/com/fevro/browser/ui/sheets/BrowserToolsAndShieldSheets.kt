package com.fevro.browser.ui.sheets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddToHomeScreen
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Feedback
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOff
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PermMedia
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.UnfoldMore
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fevro.browser.R
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.BrowserWorkspace
import com.fevro.browser.data.ImageLoadingPolicy
import com.fevro.browser.engine.TabMemorySaver
import com.fevro.browser.localization.LocalAppStrings
import com.fevro.browser.ui.screens.workspaceIconVector
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.ui.theme.WarningAmber
import com.fevro.browser.viewmodel.ContextMenuPayload
import com.fevro.browser.viewmodel.LibraryTab
import com.fevro.browser.viewmodel.SettingsSection
import com.fevro.browser.viewmodel.TabGroup
import com.fevro.browser.viewmodel.TabGroupColor
import com.fevro.browser.viewmodel.TabHistoryEntry
import com.fevro.browser.viewmodel.TabSession
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserToolsSheet(
    tab: TabSession,
    activeTabGroup: TabGroup? = null,
    tabGroups: List<TabGroup> = emptyList(),
    isBookmarked: Boolean,
    isSavedInReadingList: Boolean = false,
    unreadReadingListCount: Int = 0,
    activeDownloadCount: Int = 0,
    preferences: BrowserPreferencesState,
    onDismiss: () -> Unit,
    onGoHome: () -> Unit = {},
    onGoForward: () -> Unit = {},
    onNewTab: () -> Unit,
    onNewIncognitoTab: () -> Unit,
    onToggleBookmark: () -> Unit,
    onPinToSpeedDial: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onOpenReaderView: () -> Unit,
    onOpenReadingList: () -> Unit = {},
    onSaveToReadingList: () -> Unit = {},
    onOpenSitePermissions: () -> Unit = {},
    onOpenFindInPage: () -> Unit,
    onToggleAdBlocker: () -> Unit,
    onZoomChange: (Int) -> Unit,
    onTranslatePage: () -> Unit,
    onAssignTabToGroup: (String?) -> Unit = {},
    onCreateGroupForActiveTab: (String, TabGroupColor) -> Unit = { _, _ -> },
    onBurnSession: () -> Unit,
    onShare: () -> Unit,
    onCopyUrl: () -> Unit,
    onPrintPage: () -> Unit,
    onAddToHomeScreen: () -> Unit = {},
    onViewSource: () -> Unit,
    onOpenLibrary: (LibraryTab) -> Unit,
    onOpenDownloads: () -> Unit = {},
    savedPasswordCount: Int = 0,
    onOpenPasswords: () -> Unit = {},
    onOpenFeedback: () -> Unit,
    onOpenCustomization: () -> Unit = {},
    onOpenSettings: (SettingsSection) -> Unit,
    isWebVideoPlaying: Boolean = false,
    onEnterPictureInPicture: () -> Unit = {},
    onToggleBackgroundAudio: () -> Unit = {},
    onOpenDevTools: () -> Unit = {},
    onToggleEyeCareFilter: () -> Unit = {},
    onDuplicateTab: () -> Unit = {},
    onTogglePinTab: () -> Unit = {},
    onSetAutoRefreshInterval: (Int) -> Unit = {},
    activeUserScriptsCount: Int = 0,
    onOpenUserScripts: () -> Unit = {},
    onOpenQrShare: () -> Unit = {},
    onCaptureSnapshot: () -> Unit = {},
    onToggleMuteTab: () -> Unit = {},
    onStartElementZapper: () -> Unit = {},
    onOpenPageMedia: () -> Unit = {},
    onSaveWebArchive: () -> Unit = {},
    isWebMediaPlaying: Boolean = false,
    onCycleMediaSpeed: () -> Unit = {},
    isSplitScreenActive: Boolean = false,
    onToggleSplitScreen: () -> Unit = {},
    onOpenCommandPalette: () -> Unit = {},
    activeSiteHasNote: Boolean = false,
    onOpenSiteNotes: () -> Unit = {},
    isAutoScrollActive: Boolean = false,
    onToggleAutoScroll: () -> Unit = {},
    onHibernateIdleTabs: () -> Unit = {},
    workspaces: List<BrowserWorkspace> = listOf(BrowserWorkspace.DEFAULT),
    activeWorkspaceId: String = BrowserWorkspace.DEFAULT_ID,
    suspendedTabCount: Int = 0,
    onSelectWorkspace: (String) -> Unit = {},
    onMoveActiveTabToWorkspace: (String) -> Unit = {},
    onAdvancedToolsExpanded: () -> Unit = {}
) {
    var showBurnConfirm by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }
    var showWorkspacePicker by remember { mutableStateOf(false) }
    var showAutoRefreshPicker by remember { mutableStateOf(false) }
    var showAdvancedTools by remember { mutableStateOf(false) }
    val strings = LocalAppStrings.current
    val currentWorkspace = remember(workspaces, activeWorkspaceId) {
        workspaces.firstOrNull { it.id == activeWorkspaceId } ?: BrowserWorkspace.DEFAULT
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Clean Minimalist Header
            if (tab.isStartPage) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (tab.isIncognito) strings.privateSession else "Menu",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    IconButton(
                        onClick = { onDismiss(); onOpenSettings(SettingsSection.GENERAL) },
                        modifier = Modifier.size(38.dp).testTag("menu_header_settings")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = "Open Settings",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .background(MaterialTheme.colorScheme.primaryContainer)
                        ) {
                            Text(
                                text = tab.displayHost.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "W",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = tab.title.ifBlank { tab.displayHost },
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = tab.displayHost,
                                    style = MonoCodeStyle.copy(fontSize = 11.sp),
                                    color = if (tab.isSecure) MaterialTheme.colorScheme.onSurfaceVariant else WarningAmber,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                tab.loadTimeMs?.let { ms ->
                                    val speedColor = when {
                                        ms < 1500L -> ShieldEmerald
                                        ms < 3500L -> WarningAmber
                                        else -> MaterialTheme.colorScheme.error
                                    }
                                    Text(
                                        text = "• ${ms}ms",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = speedColor,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                        if (tab.canGoForward) {
                            IconButton(
                                onClick = { onDismiss(); onGoForward() },
                                modifier = Modifier.size(36.dp).testTag("menu_forward_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                    contentDescription = "Go forward",
                                    tint = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                        // Site info shield chip with live tracker count
                        val blockedTotal = tab.blockedCount + tab.popupsBlockedCount
                        val chipTint = if (tab.isSecure) ShieldEmerald else WarningAmber
                        Surface(
                            onClick = onOpenSitePermissions,
                            shape = RoundedCornerShape(50),
                            color = chipTint.copy(alpha = 0.13f),
                            border = BorderStroke(1.dp, chipTint.copy(alpha = 0.72f)),
                            modifier = Modifier.testTag("menu_header_permissions_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Shield,
                                    contentDescription = "Site info",
                                    tint = chipTint,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = if (blockedTotal > 0) "$blockedTotal blocked" else strings.sitePill,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = chipTint,
                                    maxLines = 1
                                )
                            }
                        }
                        IconButton(
                            onClick = { onDismiss(); onGoHome() },
                            modifier = Modifier.size(36.dp).testTag("menu_home_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = "Go to Start Page",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }

            // 2. Quick Action Grid (2 x 4 tiles with clearer names matching reference Menu)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToolTile(
                    icon = Icons.Filled.Add,
                    label = strings.newTab,
                    modifier = Modifier.weight(1f).testTag("menu_new_tab"),
                    onClick = { onDismiss(); onNewTab() }
                )
                ToolTile(
                    icon = Icons.Filled.VisibilityOff,
                    label = strings.privateMode,
                    modifier = Modifier.weight(1f).testTag("menu_incognito"),
                    onClick = { onDismiss(); onNewIncognitoTab() }
                )
                ToolTile(
                    icon = if (isBookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                    label = if (isBookmarked) strings.saved else strings.bookmark,
                    highlighted = isBookmarked,
                    enabled = !tab.isStartPage,
                    modifier = Modifier.weight(1f).testTag("menu_bookmark"),
                    onClick = { onToggleBookmark(); onDismiss() }
                )
                ToolTile(
                    icon = Icons.Filled.Share,
                    label = strings.share,
                    enabled = !tab.isStartPage,
                    modifier = Modifier.weight(1f).testTag("menu_share"),
                    onClick = { onDismiss(); onShare() }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ToolTile(
                    icon = Icons.Filled.DesktopWindows,
                    label = strings.desktop,
                    highlighted = tab.isDesktopMode,
                    enabled = !tab.isStartPage,
                    modifier = Modifier.weight(1f).testTag("menu_desktop_mode"),
                    onClick = { onToggleDesktopMode(); onDismiss() }
                )
                ToolTile(
                    icon = Icons.Filled.Article,
                    label = strings.reader,
                    highlighted = !tab.isStartPage && tab.isReaderEligible,
                    enabled = !tab.isStartPage,
                    modifier = Modifier.weight(1f).testTag("menu_reader_view"),
                    onClick = onOpenReaderView
                )
                ToolTile(
                    icon = Icons.Filled.FindInPage,
                    label = strings.find,
                    enabled = !tab.isStartPage,
                    modifier = Modifier.weight(1f).testTag("menu_find_in_page"),
                    onClick = onOpenFindInPage
                )
                ToolTile(
                    icon = Icons.Filled.Shield,
                    label = strings.adBlocker,
                    highlighted = preferences.shieldEnabledGlobally && preferences.blockAds,
                    modifier = Modifier.weight(1f).testTag("menu_ad_blocker"),
                    onClick = onToggleAdBlocker
                )
            }

            // 3. Plain Continuous Page Zoom Slider + Reset Button
            if (!tab.isStartPage) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = { onZoomChange((tab.textZoomPercent - 10).coerceAtLeast(50)) },
                            enabled = tab.textZoomPercent > 50,
                            modifier = Modifier.size(36.dp).testTag("menu_zoom_out_button")
                        ) {
                            Icon(Icons.Filled.Remove, contentDescription = "Zoom out", modifier = Modifier.size(18.dp))
                        }
                        Slider(
                            value = tab.textZoomPercent.toFloat(),
                            onValueChange = { onZoomChange((it / 5f).roundToInt() * 5) },
                            valueRange = 50f..200f,
                            colors = SliderDefaults.colors(
                                thumbColor = MaterialTheme.colorScheme.primary,
                                activeTrackColor = MaterialTheme.colorScheme.primary,
                                inactiveTrackColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.22f),
                                activeTickColor = Color.Transparent,
                                inactiveTickColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("menu_zoom_slider")
                        )
                        Text(
                            text = "${tab.textZoomPercent}%",
                            style = MonoCodeStyle.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(start = 2.dp)
                        )
                        TextButton(
                            onClick = { onZoomChange(100) },
                            enabled = tab.textZoomPercent != 100,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.testTag("menu_zoom_reset_button")
                        ) {
                            Text(
                                text = strings.reset,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold)
                            )
                        }
                    }
                }
            }

            // 4. Compact Library Quick Row (reduces vertical scrolling across the More menu)
            MenuSectionLabel(strings.sectionLibrary)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                LibraryQuickTile(
                    icon = Icons.Filled.Bookmark,
                    label = strings.bookmarks,
                    modifier = Modifier.weight(1f).testTag("menu_bookmarks"),
                    onClick = { onOpenLibrary(LibraryTab.BOOKMARKS) }
                )
                LibraryQuickTile(
                    icon = Icons.Filled.History,
                    label = strings.history,
                    modifier = Modifier.weight(1f).testTag("menu_history"),
                    onClick = { onOpenLibrary(LibraryTab.HISTORY) }
                )
                LibraryQuickTile(
                    icon = Icons.Filled.Download,
                    label = strings.downloads,
                    badgeCount = activeDownloadCount,
                    modifier = Modifier.weight(1f).testTag("menu_downloads"),
                    onClick = onOpenDownloads
                )
                LibraryQuickTile(
                    icon = Icons.Filled.MenuBook,
                    label = strings.readingList,
                    modifier = Modifier.weight(1f).testTag("menu_reading_list"),
                    onClick = onOpenReadingList
                )
                LibraryQuickTile(
                    icon = Icons.Filled.Key,
                    label = "Passwords",
                    modifier = Modifier.weight(1f).testTag("menu_password_vault"),
                    onClick = onOpenPasswords
                )
            }

            // 5. Grouped TOOLS Section
            MenuSectionLabel(strings.sectionTools)
            Column(modifier = Modifier.fillMaxWidth()) {
                SheetMenuRow(
                    icon = Icons.Filled.Bolt,
                    label = "Command Palette",
                    tag = "menu_command_palette",
                    onClick = { onDismiss(); onOpenCommandPalette() }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                if (!tab.isStartPage) {
                    SheetMenuRow(
                        icon = Icons.Filled.EditNote,
                        label = "Site Notes",
                        subtitle = if (activeSiteHasNote) "Saved" else null,
                        tag = "menu_site_notes",
                        onClick = { onDismiss(); onOpenSiteNotes() }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    SheetMenuRow(
                        icon = if (isSavedInReadingList) Icons.Filled.BookmarkAdded else Icons.Filled.BookmarkAdd,
                        label = if (isSavedInReadingList) strings.updateOfflineCopy else strings.saveToReadingList,
                        tag = "menu_save_reading_list",
                        onClick = { onSaveToReadingList(); onDismiss() }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    if (isWebMediaPlaying || isWebVideoPlaying) {
                        SheetMenuRow(
                            icon = Icons.Filled.Speed,
                            label = "Playback Speed",
                            subtitle = com.fevro.browser.engine.ElementZapperScripts.formatSpeedLabel(tab.mediaPlaybackRate),
                            tag = "menu_playback_speed",
                            onClick = onCycleMediaSpeed
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    }
                    SheetMenuRow(
                        icon = Icons.Filled.Translate,
                        label = strings.translatePage,
                        tag = "menu_translate_page",
                        onClick = { onTranslatePage(); onDismiss() }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    SheetMenuRow(
                        icon = Icons.Filled.PushPin,
                        label = strings.pinToSpeedDial,
                        tag = "menu_pin_speed_dial",
                        onClick = { onPinToSpeedDial(); onDismiss() }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    if (isWebVideoPlaying) {
                        SheetMenuRow(
                            icon = Icons.Filled.PictureInPictureAlt,
                            label = "Picture-in-Picture",
                            tag = "menu_enter_pip",
                            onClick = { onDismiss(); onEnterPictureInPicture() }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    }
                }

                if (tab.isStartPage) {
                    if (!tab.isIncognito) {
                        SheetMenuRow(
                            icon = workspaceIconVector(currentWorkspace.icon),
                            label = "Workspace",
                            subtitle = currentWorkspace.name,
                            tag = "menu_workspace_picker",
                            onClick = { showWorkspacePicker = true }
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                    }
                    SheetMenuRow(
                        icon = Icons.Filled.Folder,
                        label = strings.tabCategory,
                        subtitle = activeTabGroup?.name,
                        tag = "menu_tab_category",
                        onClick = { showCategoryPicker = true }
                    )
                } else {
                    SheetMenuRow(
                        icon = Icons.Filled.Terminal,
                        label = "Developer Tools",
                        tag = "menu_dev_tools",
                        onClick = onOpenDevTools
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                SheetMenuRow(
                    icon = Icons.Filled.Code,
                    label = "Userscripts & Custom CSS",
                    subtitle = if (activeUserScriptsCount > 0) "$activeUserScriptsCount active" else null,
                    onClick = onOpenUserScripts,
                    tag = "menu_userscripts"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                SheetMenuRow(
                    icon = Icons.Filled.Palette,
                    label = strings.customization,
                    onClick = onOpenCustomization,
                    tag = "menu_customization"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                // Expandable Advanced Tools Section
                val advancedChevronAngle by animateFloatAsState(
                    targetValue = if (showAdvancedTools) 180f else 0f,
                    animationSpec = spring(stiffness = 420f),
                    label = "advanced_tools_chevron"
                )
                val advancedCountLabel = when {
                    tab.isStartPage -> "6 tools"
                    tab.isIncognito -> "20 tools"
                    else -> "21 tools"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .testTag("menu_advanced_tools")
                        .clickable {
                            val expanding = !showAdvancedTools
                            showAdvancedTools = expanding
                            if (expanding) onAdvancedToolsExpanded()
                        }
                        .padding(horizontal = 8.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Build,
                        contentDescription = null,
                        tint = if (showAdvancedTools) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Advanced Tools",
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontWeight = if (showAdvancedTools) FontWeight.SemiBold else FontWeight.Medium
                            ),
                            color = if (showAdvancedTools) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = advancedCountLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.ExpandMore,
                        contentDescription = if (showAdvancedTools) "Collapse Advanced Tools" else "Expand Advanced Tools",
                        tint = if (showAdvancedTools) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        modifier = Modifier
                            .size(20.dp)
                            .rotate(advancedChevronAngle)
                    )
                }

                AnimatedVisibility(
                    visible = showAdvancedTools,
                    enter = expandVertically(animationSpec = tween(220)) + fadeIn(animationSpec = tween(180)),
                    exit = shrinkVertically(animationSpec = tween(180)) + fadeOut(animationSpec = tween(140))
                ) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            SheetMenuRow(
                                icon = Icons.Filled.ViewAgenda,
                                label = if (isSplitScreenActive) "Exit Split Screen" else "Split Screen",
                                subtitle = if (isSplitScreenActive) "Active" else null,
                                tag = "menu_split_screen",
                                onClick = { onDismiss(); onToggleSplitScreen() }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            SheetMenuRow(
                                icon = Icons.Filled.Memory,
                                label = "Hibernate Idle Tabs",
                                subtitle = if (suspendedTabCount > 0) {
                                    "$suspendedTabCount sleeping (~${TabMemorySaver.estimateSavedMemoryMb(suspendedTabCount)} MB)"
                                } else {
                                    "Free RAM"
                                },
                                tag = "menu_hibernate_tabs",
                                onClick = { onDismiss(); onHibernateIdleTabs() }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            SheetMenuRow(
                                icon = Icons.Filled.Bedtime,
                                label = "Eye-Care Night Warmth",
                                subtitle = if (preferences.eyeCareFilterEnabled) {
                                    "On (${preferences.eyeCareWarmthPercent}%)"
                                } else {
                                    "Off"
                                },
                                tag = "menu_eye_care_toggle",
                                onClick = onToggleEyeCareFilter
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            SheetMenuRow(
                                icon = Icons.Filled.PushPin,
                                label = if (tab.isPinned) "Unpin Current Tab" else "Pin Current Tab",
                                tag = "menu_pin_tab",
                                onClick = { onTogglePinTab(); onDismiss() }
                            )
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            SheetMenuRow(
                                icon = Icons.Filled.Tab,
                                label = "Duplicate Tab",
                                tag = "menu_duplicate_tab",
                                onClick = { onDuplicateTab(); onDismiss() }
                            )
                            if (tab.isStartPage) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.EditNote,
                                    label = "Site Notes",
                                    subtitle = if (activeSiteHasNote) "Saved" else null,
                                    tag = "menu_site_notes",
                                    onClick = { onDismiss(); onOpenSiteNotes() }
                                )
                            } else {
                                if (!tab.isIncognito) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                    SheetMenuRow(
                                        icon = workspaceIconVector(currentWorkspace.icon),
                                        label = "Workspace",
                                        subtitle = currentWorkspace.name,
                                        tag = "menu_workspace_picker",
                                        onClick = { showWorkspacePicker = true }
                                    )
                                }
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.Folder,
                                    label = strings.tabCategory,
                                    subtitle = activeTabGroup?.name,
                                    tag = "menu_tab_category",
                                    onClick = { showCategoryPicker = true }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.PermMedia,
                                    label = "Page Media",
                                    tag = "menu_page_media",
                                    onClick = { onDismiss(); onOpenPageMedia() }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = if (tab.isMuted) Icons.Filled.VolumeUp else Icons.Filled.VolumeOff,
                                    label = if (tab.isMuted) "Unmute Tab" else "Mute Tab",
                                    tag = "menu_mute_tab",
                                    onClick = { onToggleMuteTab(); onDismiss() }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.QrCode2,
                                    label = "Share QR Code",
                                    tag = "menu_qr_share",
                                    onClick = { onDismiss(); onOpenQrShare() }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.PhotoCamera,
                                    label = "Page Snapshot",
                                    tag = "menu_page_snapshot",
                                    onClick = { onDismiss(); onCaptureSnapshot() }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.Block,
                                    label = "Block Element",
                                    tag = "menu_block_element",
                                    onClick = { onDismiss(); onStartElementZapper() }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.Tune,
                                    label = strings.sitePermissions,
                                    tag = "menu_site_permissions",
                                    onClick = onOpenSitePermissions
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.Headphones,
                                    label = "Background Audio",
                                    subtitle = if (preferences.backgroundAudioEnabled) "On" else "Off",
                                    tag = "menu_toggle_background_audio",
                                    onClick = onToggleBackgroundAudio
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                val refreshSubtitle = when (tab.autoRefreshIntervalSec) {
                                    0 -> "Off"
                                    in 1..59 -> "Every ${tab.autoRefreshIntervalSec}s"
                                    else -> "Every ${tab.autoRefreshIntervalSec / 60}m"
                                }
                                SheetMenuRow(
                                    icon = Icons.Filled.Autorenew,
                                    label = "Auto-Refresh Page",
                                    subtitle = refreshSubtitle,
                                    tag = "menu_auto_refresh",
                                    onClick = { showAutoRefreshPicker = true }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.ContentCopy,
                                    label = strings.copyLinkAddress,
                                    tag = "menu_copy_link",
                                    onClick = { onCopyUrl(); onDismiss() }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.Code,
                                    label = strings.viewPageSource,
                                    tag = "menu_view_source",
                                    onClick = onViewSource
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.PictureAsPdf,
                                    label = "Save as PDF",
                                    subtitle = "Select Save as PDF in printer menu",
                                    tag = "menu_save_as_pdf",
                                    onClick = onPrintPage
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.Print,
                                    label = strings.printOrPdf,
                                    tag = "menu_print_page",
                                    onClick = onPrintPage
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.AddToHomeScreen,
                                    label = "Add to Home Screen",
                                    tag = "menu_add_to_home_screen",
                                    onClick = { onDismiss(); onAddToHomeScreen() }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.SaveAlt,
                                    label = "Save Offline (.mht)",
                                    tag = "menu_save_archive",
                                    onClick = { onDismiss(); onSaveWebArchive() }
                                )
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                SheetMenuRow(
                                    icon = Icons.Filled.UnfoldMore,
                                    label = if (isAutoScrollActive) "Stop Auto-Scroll" else "Auto-Scroll",
                                    subtitle = if (isAutoScrollActive) "Active" else null,
                                    tag = "menu_auto_scroll",
                                    onClick = { onDismiss(); onToggleAutoScroll() }
                                )
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                SheetMenuRow(
                    icon = Icons.Filled.Settings,
                    label = strings.settings,
                    onClick = { onOpenSettings(SettingsSection.GENERAL) },
                    tag = "menu_settings"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                SheetMenuRow(
                    icon = Icons.Filled.Feedback,
                    label = strings.sendFeedback,
                    onClick = onOpenFeedback,
                    tag = "menu_feedback"
                )
                if (!tab.isStartPage) {
                    Spacer(Modifier.height(10.dp))
                    // Burn All Tabs & Browsing Data Button (hidden on Start Page)
                    OutlinedButton(
                        onClick = { showBurnConfirm = true },
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("menu_burn_data_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(strings.burnAllTabsAndData, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }

    if (showAutoRefreshPicker) {
        val options = listOf(
            0 to "Off",
            15 to "Every 15 seconds",
            30 to "Every 30 seconds",
            60 to "Every 1 minute",
            300 to "Every 5 minutes"
        )
        AlertDialog(
            onDismissRequest = { showAutoRefreshPicker = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Autorenew,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Auto-Refresh Page") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEach { (sec, label) ->
                        val selected = tab.autoRefreshIntervalSec == sec
                        Surface(
                            onClick = {
                                onSetAutoRefreshInterval(sec)
                                showAutoRefreshPicker = false
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("auto_refresh_option_$sec")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                    else MaterialTheme.colorScheme.onSurface
                                )
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = "Selected",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAutoRefreshPicker = false }) { Text("Close") }
            }
        )
    }

    if (showBurnConfirm) {
        AlertDialog(
            onDismissRequest = { showBurnConfirm = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.LocalFireDepartment,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(32.dp)
                )
            },
            title = { Text(strings.burnDialogTitle) },
            text = { Text(strings.burnDialogMessage) },
            confirmButton = {
                Button(
                    onClick = {
                        showBurnConfirm = false
                        onDismiss()
                        onBurnSession()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text(strings.burnNow) }
            },
            dismissButton = {
                TextButton(onClick = { showBurnConfirm = false }) { Text(strings.cancel) }
            }
        )
    }

    if (showCategoryPicker) {
        var newCategoryName by remember { mutableStateOf("") }
        var selectedColor by remember { mutableStateOf(TabGroupColor.COBALT) }
        val presets = listOf("Work", "Research", "Shopping", "Reading", "Social", "Travel")

        AlertDialog(
            onDismissRequest = { showCategoryPicker = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.CreateNewFolder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Assign Tab Category") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (tabGroups.isNotEmpty()) {
                        Text(
                            text = "Existing Categories",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        tabGroups.forEach { group ->
                            val isAssigned = activeTabGroup?.id == group.id
                            Surface(
                                onClick = {
                                    onAssignTabToGroup(group.id)
                                    showCategoryPicker = false
                                    onDismiss()
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = if (isAssigned) {
                                    group.color.color.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                },
                                border = if (isAssigned) BorderStroke(1.dp, group.color.color) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(group.color.color)
                                    )
                                    Text(
                                        text = group.name,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (isAssigned) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Assigned",
                                            tint = group.color.color,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (activeTabGroup != null) {
                        OutlinedButton(
                            onClick = {
                                onAssignTabToGroup(null)
                                showCategoryPicker = false
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Filled.FolderOff, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Remove from \"${activeTabGroup.name}\"")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        text = "Create New Category",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        placeholder = { Text("e.g., Work, Shopping, Reading") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sheet_new_category_input")
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        presets.forEach { preset ->
                            AssistChip(
                                onClick = { newCategoryName = preset },
                                label = { Text(preset) }
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        TabGroupColor.entries.forEach { colorOption ->
                            val isSelected = selectedColor == colorOption
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape)
                                    .background(colorOption.color)
                                    .border(
                                        width = if (isSelected) 3.dp else 0.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else colorOption.color,
                                        shape = CircleShape
                                    )
                                    .clickable { selectedColor = colorOption }
                            ) {
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.Check,
                                        contentDescription = colorOption.label,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = newCategoryName.trim()
                        if (trimmed.isNotEmpty()) {
                            onCreateGroupForActiveTab(trimmed, selectedColor)
                            showCategoryPicker = false
                            onDismiss()
                        }
                    },
                    enabled = newCategoryName.isNotBlank(),
                    modifier = Modifier.testTag("sheet_create_category_confirm")
                ) {
                    Text("Create & Assign")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCategoryPicker = false }) { Text("Close") }
            }
        )
    }

    if (showWorkspacePicker && !tab.isIncognito) {
        AlertDialog(
            onDismissRequest = { showWorkspacePicker = false },
            title = { Text("Workspaces", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Switch workspace or move this tab to another space.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    workspaces.forEach { ws ->
                        val isCurrent = ws.id == currentWorkspace.id
                        Surface(
                            onClick = {
                                if (!isCurrent) onSelectWorkspace(ws.id)
                                showWorkspacePicker = false
                                onDismiss()
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isCurrent) ws.color.color.copy(alpha = 0.2f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            border = if (isCurrent) BorderStroke(1.5.dp, ws.color.color) else null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sheet_workspace_switch_${ws.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = workspaceIconVector(ws.icon),
                                    contentDescription = null,
                                    tint = ws.color.color,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = ws.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    modifier = Modifier.weight(1f)
                                )
                                if (isCurrent) {
                                    Text(
                                        text = "Active",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ws.color.color
                                    )
                                } else {
                                    TextButton(
                                        onClick = {
                                            onMoveActiveTabToWorkspace(ws.id)
                                            showWorkspacePicker = false
                                            onDismiss()
                                        },
                                        modifier = Modifier.testTag("sheet_workspace_move_${ws.id}")
                                    ) {
                                        Text("Move Tab")
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showWorkspacePicker = false }) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SwiftShieldPanelSheet(
    tab: TabSession,
    preferences: BrowserPreferencesState,
    isSiteProtected: Boolean,
    activeRuleCount: Int,
    onDismiss: () -> Unit,
    onToggleSiteProtection: () -> Unit,
    onToggleBlockAds: (Boolean) -> Unit = {},
    onToggleBlockTrackers: (Boolean) -> Unit = {},
    onToggleCosmetic: (Boolean) -> Unit,
    onToggleStripParams: (Boolean) -> Unit,
    onTogglePopups: (Boolean) -> Unit,
    onToggleAnnoyances: (Boolean) -> Unit,
    onToggleTurboMode: (Boolean) -> Unit,
    onCycleImagePolicy: () -> Unit,
    onApplyPrivacyLevel: (com.fevro.browser.data.PrivacyLevel) -> Unit = {},
    onOpenSitePermissions: () -> Unit = {},
    onOpenTrackerInspector: () -> Unit = {},
    onStartElementZapper: () -> Unit = {},
    onReloadSite: () -> Unit = {},
    onClearSiteData: () -> Unit,
    onOpenFilterSettings: () -> Unit
) {
    val privacyGrade = remember(
        tab.isStartPage,
        tab.isSecure,
        isSiteProtected,
        tab.trackerRecords,
        tab.strippedParamsCount,
        tab.popupsBlockedCount
    ) {
        if (tab.isStartPage) null
        else com.fevro.browser.engine.TrackerDirectory.computePrivacyGrade(
            isSecure = tab.isSecure,
            isSiteProtected = isSiteProtected,
            records = tab.trackerRecords.values,
            strippedParamsCount = tab.strippedParamsCount,
            popupsBlockedCount = tab.popupsBlockedCount
        )
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 26.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                val shieldTint = if (isSiteProtected) ShieldEmerald else WarningAmber
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(shieldTint.copy(alpha = 0.13f))
                ) {
                    Icon(
                        imageVector = Icons.Filled.Shield,
                        contentDescription = null,
                        tint = shieldTint,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Fevro Shield",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (tab.isSecure) Icons.Filled.Lock else Icons.Filled.Public,
                            contentDescription = null,
                            tint = if (tab.isSecure) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = if (tab.isStartPage) "Global protection active • $activeRuleCount rules"
                            else "${tab.displayHost} • ${if (tab.isSecure) "Encrypted HTTPS" else "Standard HTTP"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (privacyGrade != null) {
                    val gradeTint = when (privacyGrade.letter) {
                        "A+", "A" -> ShieldEmerald
                        "B" -> MaterialTheme.colorScheme.primary
                        "C" -> WarningAmber
                        else -> MaterialTheme.colorScheme.error
                    }
                    Surface(
                        onClick = onOpenTrackerInspector,
                        shape = CircleShape,
                        color = gradeTint.copy(alpha = 0.13f),
                        border = BorderStroke(1.dp, gradeTint.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("shield_privacy_grade_badge")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = privacyGrade.letter,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                color = gradeTint
                            )
                        }
                    }
                }
            }

            // Live Per-Tab Protection Breakdown Strip
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    MetricItem(value = "${tab.blockedCount}", label = "Ads/Trackers", isAccent = true)
                    MetricItem(value = "${tab.strippedParamsCount}", label = "Links Cleaned", isAccent = tab.strippedParamsCount > 0)
                    MetricItem(value = "${tab.popupsBlockedCount}", label = "Popups", isAccent = tab.popupsBlockedCount > 0)
                    val speedValueColor = tab.loadTimeMs?.let { ms ->
                        when {
                            ms < 1500L -> ShieldEmerald
                            ms < 3500L -> WarningAmber
                            else -> MaterialTheme.colorScheme.error
                        }
                    }
                    MetricItem(
                        value = tab.loadTimeMs?.let { "${it} ms" } ?: "$activeRuleCount",
                        label = if (tab.loadTimeMs != null) "Speed" else "Rules",
                        isAccent = false,
                        valueColor = speedValueColor
                    )
                }
            }

            // Live Blocked Trackers Card (shown on visited sites when Track Blocker is ON)
            if (!tab.isStartPage && isSiteProtected && preferences.blockTrackers) {
                val liveBlockedTrackers = remember(tab.trackerRecords) {
                    tab.trackerRecords.values
                        .filter { it.blockedHits > 0 }
                        .sortedWith(
                            compareByDescending<com.fevro.browser.engine.SiteTrackerRecord> { it.lastSeenAt }
                                .thenByDescending { it.blockedHits }
                        )
                }
                val totalBlockedHits = remember(liveBlockedTrackers) {
                    liveBlockedTrackers.sumOf { it.blockedHits }
                }
                val categoryCounts = remember(liveBlockedTrackers) {
                    liveBlockedTrackers
                        .groupBy { it.category }
                        .map { (cat, list) -> cat to list.sumOf { it.blockedHits } }
                        .sortedByDescending { it.second }
                }
                var showAllLiveTrackers by remember(tab.id) { mutableStateOf(false) }
                val livePulseTransition = rememberInfiniteTransition(label = "live_tracker_pulse")
                val liveDotAlpha by livePulseTransition.animateFloat(
                    initialValue = 0.4f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 900),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "live_dot_alpha"
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(0.75.dp, ShieldEmerald.copy(alpha = 0.42f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shield_live_blocked_trackers_card")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(ShieldEmerald.copy(alpha = liveDotAlpha))
                            )
                            Text(
                                text = "Live Blocked Trackers",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = ShieldEmerald.copy(alpha = 0.13f)
                            ) {
                                Text(
                                    text = if (totalBlockedHits > 0) "$totalBlockedHits blocked" else "Live",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = ShieldEmerald,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .clickable(onClick = onOpenTrackerInspector)
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                                    .testTag("shield_live_open_inspector")
                            ) {
                                Text(
                                    text = "Inspector",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                Icon(
                                    imageVector = Icons.Filled.ChevronRight,
                                    contentDescription = "Open Tracker Inspector",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        if (liveBlockedTrackers.isEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Actively monitoring ${tab.displayHost}. No trackers blocked yet—reload if you just enabled Track Blocker.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    onClick = onReloadSite,
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                                    modifier = Modifier.testTag("shield_live_reload_site")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Refresh,
                                            contentDescription = "Reload page",
                                            tint = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "Reload",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        } else {
                            if (categoryCounts.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    categoryCounts.forEach { (cat, hits) ->
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        ) {
                                            Text(
                                                text = "${cat.shortLabel} $hits",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            val visibleTrackers = if (showAllLiveTrackers) {
                                liveBlockedTrackers
                            } else {
                                liveBlockedTrackers.take(6)
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                visibleTrackers.forEachIndexed { idx, rec ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = rec.company,
                                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = rec.category.shortLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                                    maxLines = 1
                                                )
                                            }
                                            Text(
                                                text = rec.trackerHost,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = ShieldEmerald.copy(alpha = 0.13f)
                                        ) {
                                            Text(
                                                text = "×${rec.blockedHits}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = ShieldEmerald,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    if (idx < visibleTrackers.lastIndex) {
                                        HorizontalDivider(
                                            thickness = 0.5.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                                        )
                                    }
                                }
                            }

                            if (liveBlockedTrackers.size > 6) {
                                Text(
                                    text = if (showAllLiveTrackers) "Show fewer" else "Show all ${liveBlockedTrackers.size} blocked trackers",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { showAllLiveTrackers = !showAllLiveTrackers }
                                        .padding(vertical = 4.dp)
                                        .testTag("shield_live_toggle_expand")
                                )
                            }
                        }
                    }
                }
            }

            // One-Tap Privacy Level Switcher (Standard / Strict / Paranoid)
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Privacy Level",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = preferences.privacyLevel.tagline,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = ShieldEmerald
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        com.fevro.browser.data.PrivacyLevel.entries.forEach { level ->
                            val selected = preferences.privacyLevel == level
                            Surface(
                                onClick = { onApplyPrivacyLevel(level) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("shield_privacy_level_${level.name.lowercase()}")
                            ) {
                                Text(
                                    text = level.label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = preferences.privacyLevel.summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Per-Site Protection Switch + Site Permissions Launcher
            if (!tab.isStartPage) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Block Ads & Trackers Here", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = if (isSiteProtected) "Shield is active on ${tab.displayHost}" else "Paused for this site",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isSiteProtected,
                            onCheckedChange = { onToggleSiteProtection() },
                            modifier = Modifier.testTag("shield_site_toggle")
                        )
                    }
                }

                Surface(
                    onClick = onOpenSitePermissions,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shield_open_site_permissions")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Site Permissions",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Open Site Permissions",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Surface(
                    onClick = { onDismiss(); onStartElementZapper() },
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shield_block_element")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Block,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Block Element",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Block Element",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                val sortedRecords = remember(tab.trackerRecords) {
                    tab.trackerRecords.values.sortedByDescending { it.totalHits }
                }
                Surface(
                    onClick = onOpenTrackerInspector,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shield_blocked_trackers_list")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Site Tracker Inspector",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = if (sortedRecords.isNotEmpty()) {
                                        val companies = sortedRecords.map { it.company }.distinct().size
                                        "${sortedRecords.size} trackers across $companies ${if (companies == 1) "company" else "companies"} • Tap for per-site rules"
                                    } else {
                                        "Live Privacy Grade, per-site rules & All Sites report"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Filled.ChevronRight,
                                contentDescription = "Open Site Tracker Inspector",
                                tint = ShieldEmerald,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (sortedRecords.isNotEmpty() && !(isSiteProtected && preferences.blockTrackers)) {
                            sortedRecords.take(4).forEach { rec ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = rec.company,
                                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1
                                        )
                                        Text(
                                            text = rec.trackerHost,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(50),
                                        color = (if (rec.isCurrentlyAllowed) WarningAmber else ShieldEmerald).copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = if (rec.isCurrentlyAllowed) "Allowed" else "×${rec.blockedHits.coerceAtLeast(1)}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = if (rec.isCurrentlyAllowed) WarningAmber else ShieldEmerald,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                Surface(
                    onClick = onOpenTrackerInspector,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shield_open_global_tracker_report")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Site Tracker Inspector & Report",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = "Top tracking sites, companies stopped & per-site rules",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Icon(
                            imageVector = Icons.Filled.ChevronRight,
                            contentDescription = "Open Site Tracker Inspector",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Multi-Layer Protection Controls
            Surface(
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    ShieldToggleItem(
                        title = "Block Ads",
                        subtitle = "Stop ad networks, banners & video ad servers",
                        checked = preferences.blockAds,
                        onCheckedChange = onToggleBlockAds,
                        tag = "shield_panel_ads"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ShieldToggleItem(
                        title = "Block Trackers",
                        subtitle = "Stop analytics, tracking pixels, beacons & cross-site scripts",
                        checked = preferences.blockTrackers,
                        onCheckedChange = onToggleBlockTrackers,
                        tag = "shield_panel_trackers"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ShieldToggleItem(
                        title = "Cosmetic Ad Hiding",
                        subtitle = "Hide ad containers, sponsored slots & anti-adblock overlays",
                        checked = preferences.cosmeticBlockingEnabled,
                        onCheckedChange = onToggleCosmetic,
                        tag = "shield_panel_cosmetic"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ShieldToggleItem(
                        title = "Strip URL Tracking Params",
                        subtitle = "Remove utm_*, fbclid, gclid from links",
                        checked = preferences.stripTrackingParamsEnabled,
                        onCheckedChange = onToggleStripParams,
                        tag = "shield_panel_strip_params"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ShieldToggleItem(
                        title = "Block Popups & Ad Redirects",
                        subtitle = "Stop popunder tabs and ad hijacks",
                        checked = preferences.blockPopupsAndRedirects,
                        onCheckedChange = onTogglePopups,
                        tag = "shield_panel_popups"
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ShieldToggleItem(
                        title = "Block Cookie Banners",
                        subtitle = "Hide GDPR consent walls & unlock scroll",
                        checked = preferences.blockAnnoyances,
                        onCheckedChange = onToggleAnnoyances,
                        tag = "shield_panel_annoyances"
                    )
                }
            }

            // Quick Engine Speed Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = { onToggleTurboMode(!preferences.turboModeEnabled) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (preferences.turboModeEnabled) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.weight(1f).testTag("shield_turbo_toggle")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Bolt, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Turbo Engine", style = MaterialTheme.typography.labelLarge)
                            Text(
                                if (preferences.turboModeEnabled) "Active" else "Off",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                Surface(
                    onClick = onCycleImagePolicy,
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.weight(1f).testTag("shield_image_policy_button")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Image, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Column {
                            Text("Images", style = MaterialTheme.typography.labelLarge)
                            Text(
                                when (preferences.imageLoadingPolicy) {
                                    ImageLoadingPolicy.ALWAYS -> "Always"
                                    ImageLoadingPolicy.LAZY_OPTIMIZED -> "Lazy Fast"
                                    ImageLoadingPolicy.BLOCK_IMAGES -> "Blocked"
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!tab.isStartPage) {
                    OutlinedButton(
                        onClick = { onClearSiteData(); onDismiss() },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Site Data")
                    }
                }
                Button(
                    onClick = { onDismiss(); onOpenFilterSettings() },
                    modifier = Modifier.weight(1f).testTag("shield_manage_filters_button")
                ) {
                    Icon(Icons.Filled.Speed, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Filter Lists")
                }
            }
        }
    }
}

@Composable
private fun ShieldToggleItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LinkContextMenuSheet(
    payload: ContextMenuPayload,
    onDismiss: () -> Unit,
    onOpenNewTab: (String) -> Unit,
    onOpenIncognito: (String) -> Unit,
    onDownloadUrl: (String, Boolean) -> Unit,
    onCopyUrl: (String) -> Unit,
    onShareUrl: (String) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (payload.isImage) "Image Options" else "Link Options",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = payload.url,
                style = MonoCodeStyle,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            SheetMenuRow(Icons.Filled.OpenInNew, "Open in New Tab", onClick = { onOpenNewTab(payload.url); onDismiss() })
            SheetMenuRow(Icons.Filled.VisibilityOff, "Open in Incognito Tab", onClick = { onOpenIncognito(payload.url); onDismiss() })
            SheetMenuRow(
                icon = Icons.Filled.Download,
                label = if (payload.isImage) "Download Image" else "Download Link",
                onClick = { onDownloadUrl(payload.url, payload.isImage); onDismiss() }
            )
            SheetMenuRow(Icons.Filled.ContentCopy, "Copy Address", onClick = { onCopyUrl(payload.url); onDismiss() })
            SheetMenuRow(Icons.Filled.Share, "Share Link", onClick = { onShareUrl(payload.url); onDismiss() })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TabHistoryBottomSheet(
    entries: List<TabHistoryEntry>,
    onDismiss: () -> Unit,
    onSelectIndex: (Int) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding()
        ) {
            Text("Tab Navigation History", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 10.dp))
            LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items(entries, key = { it.index }) { entry ->
                    Surface(
                        onClick = { onSelectIndex(entry.index) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (entry.isCurrent) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
                        else MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = if (entry.isCurrent) FontWeight.Bold else FontWeight.Normal
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = entry.url,
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToolTile(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = when {
            !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f)
            highlighted -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.48f)
        },
        border = when {
            !enabled -> null
            highlighted -> BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
            else -> BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        },
        modifier = modifier.height(68.dp)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
                    highlighted -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.height(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Medium
                ),
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.32f)
                    highlighted -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LibraryQuickTile(
    icon: ImageVector,
    label: String,
    badgeCount: Int = 0,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.36f),
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f)),
        modifier = modifier.height(62.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Column(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Box(contentAlignment = Alignment.TopEnd) {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.size(19.dp)
                    )
                    if (badgeCount > 0) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .background(MaterialTheme.colorScheme.primary, CircleShape)
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 10.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun MenuSectionLabel(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.8.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
        modifier = Modifier.padding(start = 6.dp, top = 6.dp)
    )
}

@Composable
private fun SheetMenuRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    badgeCount: Int = 0,
    tag: String? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (badgeCount > 0) {
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Text(
                    text = "$badgeCount",
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
            }
        }
        Icon(
            imageVector = Icons.Filled.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun MetricItem(
    value: String,
    label: String,
    isAccent: Boolean,
    valueColor: Color? = null
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
            color = valueColor ?: if (isAccent) ShieldEmerald else MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
