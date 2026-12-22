package com.fevro.browser.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.R
import com.fevro.browser.data.ReadingListEntity
import com.fevro.browser.ui.components.OfflineHopMiniGame
import com.fevro.browser.ui.theme.LocalIsDarkTheme
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.ui.theme.WarningAmber
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-screen, atmospheric offline browsing experience shown when a tab cannot
 * reach the internet. Adapts seamlessly to Light, Dark, AMOLED, and Dynamic themes,
 * offers quick connectivity diagnostics and native Network Settings access, surfaces
 * saved offline Reading List articles, and includes the playable Fevro Hop mini-game.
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
    val bgColor = MaterialTheme.colorScheme.background
    val clipboardManager = LocalClipboardManager.current

    var isCheckingConnection by remember { mutableStateOf(false) }
    var isGameExpanded by remember { mutableStateOf(false) }
    var copiedUrl by remember { mutableStateOf(false) }

    LaunchedEffect(isCheckingConnection) {
        if (isCheckingConnection) {
            delay(1000)
            isCheckingConnection = false
        }
    }

    LaunchedEffect(copiedUrl) {
        if (copiedUrl) {
            delay(1600)
            copiedUrl = false
        }
    }

    val accentColor by animateColorAsState(
        targetValue = when {
            isOnline -> ShieldEmerald
            isCheckingConnection -> primary
            else -> primary
        },
        animationSpec = tween(360),
        label = "offline_accent_glow"
    )

    val statusColor by animateColorAsState(
        targetValue = when {
            isOnline -> ShieldEmerald
            isCheckingConnection -> primary
            else -> WarningAmber
        },
        animationSpec = tween(300),
        label = "offline_status_color"
    )

    val cardSurface = if (isDark) {
        MaterialTheme.colorScheme.surfaceContainerLow
    } else {
        MaterialTheme.colorScheme.surface
    }
    val subtleBorder = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.52f else 0.72f)
    val offlinePreviewArticles = remember(readingList) { readingList.take(3) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(bgColor)
            .drawBehind {
                // Soft dual-layer atmospheric aura behind the signal beacon
                val auraCenter = Offset(size.width * 0.5f, size.height * 0.19f)
                val primaryRadius = size.minDimension * 0.72f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            accentColor.copy(alpha = if (isDark) 0.16f else 0.10f),
                            accentColor.copy(alpha = if (isDark) 0.05f else 0.03f),
                            Color.Transparent
                        ),
                        center = auraCenter,
                        radius = primaryRadius
                    ),
                    radius = primaryRadius,
                    center = auraCenter
                )
                val secondaryCenter = Offset(size.width * 0.82f, size.height * 0.30f)
                val secondaryRadius = size.minDimension * 0.42f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            statusColor.copy(alpha = if (isDark) 0.09f else 0.05f),
                            Color.Transparent
                        ),
                        center = secondaryCenter,
                        radius = secondaryRadius
                    ),
                    radius = secondaryRadius,
                    center = secondaryCenter
                )
            }
            .testTag("offline_browsing_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Spacer(Modifier.height(6.dp))

                // 1. Live Signal Beacon Hero Illustration
                OfflineSignalBeacon(
                    isOnline = isOnline,
                    isChecking = isCheckingConnection,
                    accentColor = accentColor,
                    statusColor = statusColor
                )

                // 2. Live Status Pill + Headline
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.padding(horizontal = 4.dp)
                ) {
                    val statusText = when {
                        isOnline -> "${stringResource(R.string.offline_status_reconnected)} ($transportLabel)"
                        isCheckingConnection -> stringResource(R.string.offline_status_checking)
                        else -> stringResource(R.string.offline_status_waiting)
                    }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = statusColor.copy(alpha = if (isDark) 0.16f else 0.11f),
                        border = BorderStroke(1.dp, statusColor.copy(alpha = if (isDark) 0.36f else 0.30f)),
                        modifier = Modifier.testTag("offline_status_pill")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (isCheckingConnection && !isOnline) {
                                CircularProgressIndicator(
                                    strokeWidth = 2.dp,
                                    color = statusColor,
                                    modifier = Modifier.size(12.dp)
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                            }
                            Text(
                                text = statusText,
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Text(
                        text = if (isOnline) stringResource(R.string.offline_banner_reconnected) else stringResource(R.string.offline_title),
                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = if (isOnline) {
                            "Connection restored. Tap below to load your page right away."
                        } else {
                            stringResource(R.string.offline_subtitle)
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 8.dp)
                    )
                }

                // 3. Queued Site Card with Copy-Link Action
                if (url.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = cardSurface,
                        border = BorderStroke(1.dp, subtleBorder),
                        tonalElevation = if (isDark) 1.dp else 0.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(accentColor.copy(alpha = if (isDark) 0.16f else 0.10f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Language,
                                    contentDescription = null,
                                    tint = accentColor,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(
                                    text = displayHost.ifBlank { url },
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = url,
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(
                                onClick = {
                                    clipboardManager.setText(AnnotatedString(url))
                                    copiedUrl = true
                                },
                                modifier = Modifier.testTag("offline_copy_url_button")
                            ) {
                                Icon(
                                    imageVector = if (copiedUrl) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                    contentDescription = if (copiedUrl) "Link copied" else "Copy page link",
                                    tint = if (copiedUrl) ShieldEmerald else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }

                // 4. Primary Retry Button + Spacious 3-Tile Quick Actions (Zero Truncation)
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val ctaColor by animateColorAsState(
                        targetValue = if (isOnline) ShieldEmerald else primary,
                        animationSpec = tween(260),
                        label = "offline_cta_color"
                    )
                    Button(
                        onClick = {
                            if (!isOnline) isCheckingConnection = true
                            onRetry()
                        },
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ctaColor,
                            contentColor = if (isOnline) Color.White else MaterialTheme.colorScheme.onPrimary
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag("offline_retry_button")
                    ) {
                        AnimatedContent(
                            targetState = Triple(isOnline, isCheckingConnection, Unit),
                            transitionSpec = { fadeIn(tween(150)).togetherWith(fadeOut(tween(120))) },
                            label = "retry_button_content"
                        ) { (online, checking, _) ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                if (checking && !online) {
                                    CircularProgressIndicator(
                                        strokeWidth = 2.2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (online) Icons.Rounded.Wifi else Icons.Rounded.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(9.dp))
                                Text(
                                    text = when {
                                        online -> stringResource(R.string.offline_load_page_now)
                                        checking -> stringResource(R.string.offline_status_checking)
                                        else -> stringResource(R.string.offline_try_again)
                                    },
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OfflineQuickActionTile(
                            icon = Icons.Rounded.WifiFind,
                            label = "Network",
                            onClick = onOpenNetworkSettings,
                            tint = primary,
                            cardSurface = cardSurface,
                            borderColor = subtleBorder,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("offline_network_settings_button")
                        )
                        OfflineQuickActionTile(
                            icon = Icons.Rounded.AutoStories,
                            label = if (readingList.isNotEmpty()) "Saved (${readingList.size})" else "Saved",
                            onClick = onOpenReadingList,
                            tint = ShieldEmerald,
                            cardSurface = cardSurface,
                            borderColor = subtleBorder,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("offline_saved_shortcut_button")
                        )
                        OfflineQuickActionTile(
                            icon = Icons.Rounded.Home,
                            label = "Home",
                            onClick = onGoHome,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            cardSurface = cardSurface,
                            borderColor = subtleBorder,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("offline_go_home_button")
                        )
                    }
                }

                // 5. Quick Connection Checklist (Calm & Scannable)
                if (!isOnline) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = if (isDark) 0.72f else 0.85f),
                        border = BorderStroke(1.dp, subtleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OfflineHintChip("Turn off Airplane")
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                            OfflineHintChip("Check Wi-Fi / Data")
                            Box(
                                modifier = Modifier
                                    .size(4.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.outlineVariant)
                            )
                            OfflineHintChip("Auto-retries")
                        }
                    }
                }

                // 6. Expandable "Fevro Hop" Playable Offline Mini-Game Card
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = cardSurface,
                    border = BorderStroke(
                        width = if (isGameExpanded) 1.25.dp else 1.dp,
                        color = if (isGameExpanded) primary.copy(alpha = 0.48f) else subtleBorder
                    ),
                    tonalElevation = if (isDark) 2.dp else 1.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("offline_game_card")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    isGameExpanded = !isGameExpanded
                                    if (!isGameExpanded) onGameActiveChanged(false)
                                }
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                                .testTag("offline_game_toggle"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(
                                                primary.copy(alpha = if (isDark) 0.28f else 0.16f),
                                                ShieldEmerald.copy(alpha = if (isDark) 0.20f else 0.12f)
                                            )
                                        )
                                    )
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SportsEsports,
                                    contentDescription = "Play Fevro Hop mini-game",
                                    tint = primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = stringResource(R.string.offline_game_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = primary.copy(alpha = if (isDark) 0.22f else 0.12f)
                                    ) {
                                        Text(
                                            text = if (isGameExpanded) "ACTIVE" else "PLAY",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = primary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = stringResource(R.string.offline_game_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = if (isGameExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (isGameExpanded) "Collapse mini-game" else "Expand mini-game",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        AnimatedVisibility(
                            visible = isGameExpanded,
                            enter = expandVertically(spring(dampingRatio = 0.8f, stiffness = 360f)) + fadeIn(tween(180)),
                            exit = shrinkVertically(spring(dampingRatio = 0.9f, stiffness = 380f)) + fadeOut(tween(120))
                        ) {
                            OfflineHopMiniGame(
                                onPlayingStateChanged = onGameActiveChanged,
                                modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                            )
                        }
                    }
                }

                // 7. Saved Offline Reading List Shelf
                if (offlinePreviewArticles.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = cardSurface,
                        border = BorderStroke(1.dp, subtleBorder),
                        tonalElevation = if (isDark) 2.dp else 1.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_reading_list_shelf")
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OfflinePin,
                                        contentDescription = null,
                                        tint = ShieldEmerald,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = stringResource(R.string.offline_read_saved_title),
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                TextButton(
                                    onClick = onOpenReadingList,
                                    modifier = Modifier.testTag("offline_view_all_reading_list")
                                ) {
                                    Text("View all (${readingList.size})")
                                }
                            }

                            offlinePreviewArticles.forEachIndexed { index, item ->
                                if (index > 0) {
                                    HorizontalDivider(
                                        color = subtleBorder.copy(alpha = 0.6f),
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onOpenOfflineArticle(item) }
                                        .padding(horizontal = 16.dp, vertical = 12.dp)
                                        .testTag("offline_saved_article_${item.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(11.dp))
                                            .background(ShieldEmerald.copy(alpha = if (isDark) 0.18f else 0.12f))
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.AutoStories,
                                            contentDescription = null,
                                            tint = ShieldEmerald,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${item.siteName.ifBlank { "Saved page" }} • ${item.readingMinutes} min read",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                        }
                    }
                } else {
                    Surface(
                        onClick = onOpenReadingList,
                        shape = RoundedCornerShape(18.dp),
                        color = cardSurface,
                        border = BorderStroke(1.dp, subtleBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("offline_reading_list_tip")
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
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(ShieldEmerald.copy(alpha = if (isDark) 0.16f else 0.12f))
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.MenuBook,
                                    contentDescription = null,
                                    tint = ShieldEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Save pages for offline",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "Add articles to Reading List to read smoothly anytime without internet.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
            }
        }
    }
}

@Composable
private fun OfflineQuickActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    tint: Color,
    cardSurface: Color,
    borderColor: Color,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = cardSurface,
        border = BorderStroke(1.dp, borderColor),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(tint.copy(alpha = if (isDark) 0.18f else 0.11f))
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(18.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OfflineHintChip(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis
    )
}

@Composable
private fun OfflineSignalBeacon(
    isOnline: Boolean,
    isChecking: Boolean,
    accentColor: Color,
    statusColor: Color
) {
    val isDark = LocalIsDarkTheme.current
    val infiniteTransition = rememberInfiniteTransition(label = "offline_beacon")
    val waveProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isChecking) 1150 else 2800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "beacon_wave"
    )
    val orbitAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (isChecking) 2200 else 7500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "beacon_orbit"
    )
    val medallionScale by animateFloatAsState(
        targetValue = when {
            isOnline -> 1.08f
            isChecking -> 0.96f
            else -> 1f
        },
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 320f),
        label = "medallion_scale"
    )
    val dashEffect = remember {
        PathEffect.dashPathEffect(floatArrayOf(14f, 12f), 0f)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(152.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.49f
            val baseR = size.minDimension * 0.25f

            // Two staggered breathing radar rings
            listOf(waveProgress, (waveProgress + 0.5f) % 1f).forEach { p ->
                val radius = baseR + (maxR - baseR) * p
                val alpha = (1f - p) * (if (isDark) 0.40f else 0.30f)
                drawCircle(
                    color = accentColor.copy(alpha = alpha),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            }

            // Rotating dashed orbital arc
            val orbitR = size.minDimension * 0.39f
            rotate(degrees = orbitAngle * 0.35f, pivot = center) {
                drawCircle(
                    color = accentColor.copy(alpha = if (isDark) 0.22f else 0.18f),
                    radius = orbitR,
                    center = center,
                    style = Stroke(width = 1.2.dp.toPx(), pathEffect = dashEffect)
                )
            }

            // Ambient satellite dot + glowing signal particle
            val rad = Math.toRadians(orbitAngle.toDouble())
            val dotPos = Offset(
                x = center.x + (orbitR * cos(rad)).toFloat(),
                y = center.y + (orbitR * sin(rad)).toFloat()
            )
            drawCircle(
                color = statusColor.copy(alpha = 0.28f),
                radius = 9.dp.toPx() * 0.55f,
                center = dotPos
            )
            drawCircle(
                color = statusColor,
                radius = 4.dp.toPx(),
                center = dotPos
            )

            val minorRad = Math.toRadians((orbitAngle + 180f).toDouble())
            val minorPos = Offset(
                x = center.x + (orbitR * cos(minorRad)).toFloat(),
                y = center.y + (orbitR * sin(minorRad)).toFloat()
            )
            drawCircle(
                color = accentColor.copy(alpha = 0.55f),
                radius = 2.5.dp.toPx(),
                center = minorPos
            )
        }

        // Layered frosted central medallion
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(82.dp)
                .scale(medallionScale)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = if (isDark) 0.12f else 0.08f))
                .border(1.dp, accentColor.copy(alpha = 0.22f), CircleShape)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(66.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                accentColor.copy(alpha = if (isDark) 0.26f else 0.16f),
                                MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.94f else 0.98f)
                            )
                        )
                    )
                    .border(1.4.dp, statusColor.copy(alpha = 0.50f), CircleShape)
            ) {
                Icon(
                    imageVector = if (isOnline) Icons.Rounded.Wifi else Icons.Rounded.WifiOff,
                    contentDescription = if (isOnline) "Connected to internet" else "No internet connection",
                    tint = if (isOnline) ShieldEmerald else statusColor,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
    }
}
