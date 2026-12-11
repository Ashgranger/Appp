package com.fevro.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CollectionsBookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.data.ToolbarShortcutAction
import com.fevro.browser.ui.theme.WarningAmber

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

/**
 * Expandable / pinnable customizable Quick Actions row docked directly above the bottom toolbar.
 */
@Composable
fun BottomQuickActionsDock(
    visible: Boolean,
    actions: List<ToolbarShortcutAction>,
    onActionClick: (ToolbarShortcutAction) -> Unit,
    onCustomizeClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeActions = actions.ifEmpty { ToolbarShortcutAction.DEFAULT_BOTTOM_QUICK_ACTIONS }

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(tween(170, easing = FastOutSlowInEasing)) + fadeIn(tween(130)),
        exit = shrinkVertically(tween(140, easing = FastOutSlowInEasing)) + fadeOut(tween(100)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bottom_quick_actions_menu"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(activeActions, key = { it.name }) { action ->
                    val iconTint = when (action) {
                        ToolbarShortcutAction.BURN_SESSION -> MaterialTheme.colorScheme.error
                        ToolbarShortcutAction.EYE_CARE -> WarningAmber
                        ToolbarShortcutAction.BOOKMARKS,
                        ToolbarShortcutAction.HISTORY,
                        ToolbarShortcutAction.DOWNLOADS -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Surface(
                        onClick = { onActionClick(action) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        border = BorderStroke(
                            0.75.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                        ),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("quick_action_pill_${action.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = iconForToolbarAction(action),
                                contentDescription = null,
                                tint = iconTint,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                item(key = "customize_quick_actions") {
                    Surface(
                        onClick = onCustomizeClick,
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(
                            0.75.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier
                            .height(38.dp)
                            .testTag("quick_actions_customize_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = "Customize quick actions",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Edit",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickActionsCustomizerSheet(
    selectedActions: List<ToolbarShortcutAction>,
    pinQuickActionsBar: Boolean,
    onToggleAction: (ToolbarShortcutAction) -> Unit,
    onMoveAction: (ToolbarShortcutAction, Int) -> Unit,
    onTogglePinBar: (Boolean) -> Unit,
    onResetDefaults: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.testTag("quick_actions_customizer_sheet")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 4.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Quick Actions Menu",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onResetDefaults,
                        modifier = Modifier.testTag("quick_actions_reset_button")
                    ) {
                        Text("Reset")
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("quick_actions_customizer_close")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close quick actions customizer"
                        )
                    }
                }
            }

            // Pin toggle
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Always show above bottom bar",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = pinQuickActionsBar,
                        onCheckedChange = onTogglePinBar,
                        modifier = Modifier.testTag("quick_actions_pin_switch")
                    )
                }
            }

            // Active order preview & reorder strip
            Text(
                text = "Active Order (${selectedActions.size}/10)",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                selectedActions.forEachIndexed { index, action ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
                        modifier = Modifier.testTag("quick_action_active_${action.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            IconButton(
                                onClick = { onMoveAction(action, -1) },
                                enabled = index > 0,
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("quick_action_move_left_${action.name.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Move ${action.label} left",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            Icon(
                                imageVector = iconForToolbarAction(action),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = action.label,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            IconButton(
                                onClick = { onMoveAction(action, 1) },
                                enabled = index < selectedActions.lastIndex,
                                modifier = Modifier
                                    .size(28.dp)
                                    .testTag("quick_action_move_right_${action.name.lowercase()}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Move ${action.label} right",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Toggleable catalog of actions
            Text(
                text = "Actions",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToolbarShortcutAction.QUICK_MENU_CANDIDATES.forEach { action ->
                    val isSelected = action in selectedActions
                    FilterChip(
                        selected = isSelected,
                        onClick = { onToggleAction(action) },
                        leadingIcon = {
                            Icon(
                                imageVector = iconForToolbarAction(action),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(action.label) },
                        modifier = Modifier.testTag("quick_action_toggle_${action.name.lowercase()}")
                    )
                }
            }
        }
    }
}
