package com.fevro.browser.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.viewmodel.TabGroup
import com.fevro.browser.viewmodel.TabSession

/**
 * Compact, color-coded in-browser Tab Group Strip shown whenever the active tab belongs to a group.
 * Provides instant one-tap sibling tab switching, suspended-tab indicators, and one-tap "+ tab in group".
 */
@Composable
fun TabGroupStripBar(
    group: TabGroup?,
    groupTabs: List<TabSession>,
    activeTabId: String,
    visible: Boolean,
    showTopDivider: Boolean,
    onSelectTab: (String) -> Unit,
    onCloseTab: (String) -> Unit,
    onAddTabInGroup: () -> Unit,
    onOpenGroupInSwitcher: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shouldShow = visible && group != null && groupTabs.isNotEmpty()
    AnimatedVisibility(
        visible = shouldShow,
        enter = expandVertically(tween(150)) + fadeIn(tween(130)),
        exit = shrinkVertically(tween(140)) + fadeOut(tween(110)),
        modifier = modifier
    ) {
        val currentGroup = group ?: return@AnimatedVisibility
        val accent = currentGroup.color.color

        Surface(
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("in_browser_tab_group_strip")
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(accent.copy(alpha = 0.08f))
            ) {
                if (showTopDivider) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = accent.copy(alpha = 0.35f),
                        modifier = Modifier.align(Alignment.TopCenter)
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Group Name Pill (tap to open Tab Switcher filtered to this group)
                    Surface(
                        onClick = onOpenGroupInSwitcher,
                        shape = RoundedCornerShape(50),
                        color = accent.copy(alpha = 0.2f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                        modifier = Modifier.testTag("tab_group_strip_badge")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Text(
                                text = currentGroup.name,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 88.dp)
                            )
                        }
                    }

                    // Sibling Tab Pills
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        contentPadding = PaddingValues(end = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(groupTabs, key = { it.id }) { tab ->
                            val isActive = tab.id == activeTabId
                            Surface(
                                onClick = { onSelectTab(tab.id) },
                                shape = RoundedCornerShape(50),
                                color = if (isActive) {
                                    MaterialTheme.colorScheme.surface
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                                },
                                border = BorderStroke(
                                    width = if (isActive) 1.25.dp else 0.75.dp,
                                    color = if (isActive) accent else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                                ),
                                shadowElevation = if (isActive) 1.dp else 0.dp,
                                modifier = Modifier.testTag("tab_group_strip_tab_${tab.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(
                                        start = 9.dp,
                                        end = if (isActive && groupTabs.size > 1) 4.dp else 9.dp,
                                        top = 5.dp,
                                        bottom = 5.dp
                                    ),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            tab.isSleeping -> Icons.Filled.Bedtime
                                            tab.isPinned -> Icons.Filled.PushPin
                                            else -> Icons.Filled.Public
                                        },
                                        contentDescription = if (tab.isSleeping) "Suspended tab" else null,
                                        tint = when {
                                            tab.isSleeping -> MaterialTheme.colorScheme.secondary
                                            isActive -> accent
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = tab.title.ifBlank { tab.displayHost },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface.copy(
                                            alpha = if (tab.isSleeping && !isActive) 0.7f else 1f
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.widthIn(max = 112.dp)
                                    )
                                    if (isActive && groupTabs.size > 1) {
                                        IconButton(
                                            onClick = { onCloseTab(tab.id) },
                                            modifier = Modifier
                                                .size(20.dp)
                                                .testTag("tab_group_strip_close_${tab.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Close tab",
                                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.size(12.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Add New Tab directly into this Group
                    Surface(
                        onClick = onAddTabInGroup,
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.18f),
                        border = BorderStroke(0.75.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .size(30.dp)
                            .testTag("tab_group_strip_add_tab")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.Add,
                                contentDescription = "New tab in ${currentGroup.name}",
                                tint = accent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }

                if (!showTopDivider) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = accent.copy(alpha = 0.35f),
                        modifier = Modifier.align(Alignment.BottomCenter)
                    )
                }
            }
        }
    }
}
