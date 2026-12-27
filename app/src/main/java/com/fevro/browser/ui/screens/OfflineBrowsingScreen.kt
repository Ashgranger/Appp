package com.fevro.browser.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fevro.browser.R
import com.fevro.browser.data.ReadingListEntity
import com.fevro.browser.ui.components.OfflineHopMiniGame
import com.fevro.browser.ui.theme.LocalIsDarkTheme
import com.fevro.browser.ui.theme.ShieldEmerald
import kotlinx.coroutines.delay

/**
 * Minimal modern browser offline page (flat background, left-aligned typography,
 * crisp troubleshooting list, pill reload button, hairline-separated saved pages
 * and collapsible Fevro Hop mini-game).
 */
@Composable
fun OfflineBrowsingScreen(
    url: String,
    displayHost: String,
    isOnline: Boolean,
    transportLabel: String,
    readingList: List<ReadingListEntity>,
    onRetry: () -> Unit,
    onOpenNetworkSettings: () -> Unit,
    onGoHome: () -> Unit,
    onOpenReadingList: () -> Unit,
    onOpenOfflineArticle: (ReadingListEntity) -> Unit,
    onGameActiveChanged: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val primary = MaterialTheme.colorScheme.primary
    val hairline = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.45f else 0.65f)

    var isCheckingConnection by remember { mutableStateOf(false) }
    var isGameExpanded by remember { mutableStateOf(false) }

    LaunchedEffect(isCheckingConnection) {
        if (isCheckingConnection) {
            delay(1000)
            isCheckingConnection = false
        }
    }

    val accentColor by animateColorAsState(
        targetValue = if (isOnline) ShieldEmerald else primary,
        animationSpec = tween(260),
        label = "offline_accent"
    )

    val hostLabel = displayHost.ifBlank { url }
    val offlinePreviewArticles = remember(readingList) { readingList.take(3) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("offline_browsing_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 28.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top
        ) {
            Spacer(Modifier.height(28.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 420.dp),
                horizontalAlignment = Alignment.Start
            ) {
                // Minimal flat browser emblem
                Icon(
                    imageVector = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                    contentDescription = if (isOnline) "Connected" else "No internet connection",
                    tint = if (isOnline) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(44.dp)
                )

                Spacer(Modifier.height(22.dp))

                Text(
                    text = if (isOnline) stringResource(R.string.offline_banner_reconnected) else "No internet",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = (-0.4).sp
                    ),
                    color = MaterialTheme.colorScheme.onBackground
                )

                Spacer(Modifier.height(8.dp))

                Text(
                    text = if (isOnline) {
                        if (transportLabel.isNotBlank()) "Connected via $transportLabel. Ready to reload."
                        else "Your connection is restored. Ready to reload."
                    } else {
                        if (hostLabel.isNotBlank()) "Can’t reach $hostLabel right now."
                        else "Check your connection and try again."
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (!isOnline) {
                    Spacer(Modifier.height(18.dp))
                    Text(
                        text = "Try:",
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    OfflineBulletRow("Checking the mobile data or Wi-Fi connection")
                    OfflineBulletRow("Turning off Airplane mode if it’s enabled")
                    OfflineBulletRow("Reconnecting — this page will reload automatically")
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = when {
                        isOnline -> "STATUS_ONLINE"
                        isCheckingConnection -> "CHECKING_CONNECTION"
                        else -> "ERR_INTERNET_DISCONNECTED"
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = FontFamily.Monospace,
                        letterSpacing = 0.4.sp
                    ),
                    color = if (isOnline) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                )

                Spacer(Modifier.height(28.dp))

                // Modern browser action row: solid pill Reload + quiet secondary links
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            if (!isOnline) isCheckingConnection = true
                            onRetry()
                        },
                        shape = RoundedCornerShape(50),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = if (isOnline) Color.White else MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("offline_retry_button")
                    ) {
                        AnimatedContent(
                            targetState = isOnline to isCheckingConnection,
                            transitionSpec = { fadeIn(tween(150)).togetherWith(fadeOut(tween(120))) },
                            label = "retry_btn"
                        ) { (online, checking) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (checking && !online) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (online) Icons.Rounded.Wifi else Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = when {
                                        online -> "Reload"
                                        checking -> "Checking…"
                                        else -> "Reload"
                                    },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold)
                                )
                            }
                        }
                    }

                    TextButton(
                        onClick = onOpenNetworkSettings,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("offline_network_settings_button")
                    ) {
                        Text("Settings")
                    }

                    TextButton(
                        onClick = onGoHome,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("offline_go_home_button")
                    ) {
                        Text("Home")
                    }
                }

                // Hairline-separated saved offline articles (shown only when articles exist)
                if (offlinePreviewArticles.isNotEmpty()) {
                    Spacer(Modifier.height(32.dp))
                    HorizontalDivider(thickness = 0.75.dp, color = hairline)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_reading_list_shelf")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 10.dp, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AutoStories,
                                    contentDescription = null,
                                    tint = ShieldEmerald,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = stringResource(R.string.offline_read_saved_title),
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            TextButton(
                                onClick = onOpenReadingList,
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("offline_view_all_reading_list")
                            ) {
                                Text("View all")
                            }
                        }
                        offlinePreviewArticles.forEachIndexed { index, item ->
                            if (index > 0) {
                                HorizontalDivider(thickness = 0.5.dp, color = hairline)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onOpenOfflineArticle(item) }
                                    .padding(vertical = 12.dp)
                                    .testTag("offline_saved_article_${item.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.siteName.ifBlank { "Saved page" },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Open saved article",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // Minimal collapsible mini-game strip
                Spacer(Modifier.height(if (offlinePreviewArticles.isNotEmpty()) 12.dp else 32.dp))
                HorizontalDivider(thickness = 0.75.dp, color = hairline)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offline_game_card")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                isGameExpanded = !isGameExpanded
                                if (!isGameExpanded) onGameActiveChanged(false)
                            }
                            .padding(vertical = 14.dp)
                            .testTag("offline_game_toggle"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SportsEsports,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(19.dp)
                        )
                        Text(
                            text = stringResource(R.string.offline_game_title),
                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = if (isGameExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                            contentDescription = if (isGameExpanded) "Collapse mini-game" else "Play mini-game",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    AnimatedVisibility(
                        visible = isGameExpanded,
                        enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = 360f)) + fadeIn(tween(160)),
                        exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 380f)) + fadeOut(tween(120))
                    ) {
                        OfflineHopMiniGame(
                            onPlayingStateChanged = onGameActiveChanged,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }
                }
                HorizontalDivider(thickness = 0.75.dp, color = hairline)
            }
        }
    }
}

@Composable
private fun OfflineBulletRow(text: String) {
    Row(
        modifier = Modifier.padding(vertical = 2.dp),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "•",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
