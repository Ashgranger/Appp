package com.fevro.browser.ui.sheets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Cookie
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.data.SitePermissionEntity
import com.fevro.browser.data.SitePermissionPolicy
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.ui.theme.ShieldEmerald
import com.fevro.browser.ui.theme.WarningAmber
import com.fevro.browser.viewmodel.PendingSitePermissionPrompt
import com.fevro.browser.viewmodel.SitePermissionKind
import com.fevro.browser.viewmodel.TabSession
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SitePermissionsSheet(
    tab: TabSession,
    permission: SitePermissionEntity,
    globalDefaultZoomPercent: Int = 100,
    isShieldActive: Boolean,
    onDismiss: () -> Unit,
    onUpdatePermission: ((SitePermissionEntity) -> SitePermissionEntity, Boolean) -> Unit,
    onToggleShield: () -> Unit,
    onLoadCookies: () -> List<com.fevro.browser.viewmodel.SiteCookieEntry> = { emptyList() },
    onDeleteCookie: (String) -> Unit = {},
    onClearSiteCookies: () -> Unit = {},
    onClearSiteData: () -> Unit,
    onResetPermissions: () -> Unit
) {
    var cookiesExpanded by remember(tab.url) { mutableStateOf(false) }
    var siteCookies by remember(tab.url) { mutableStateOf(onLoadCookies()) }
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
            // Connection & Host Header
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    val badgeColor = if (tab.isSecure) ShieldEmerald else WarningAmber
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(badgeColor.copy(alpha = 0.13f))
                    ) {
                        Icon(
                            imageVector = if (tab.isSecure) Icons.Filled.Lock else Icons.Filled.Public,
                            contentDescription = null,
                            tint = badgeColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = tab.displayHost,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (tab.isSecure) {
                                "Connection is secure (HTTPS)"
                            } else {
                                "Unencrypted HTTP connection"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = badgeColor
                        )
                    }
                    Surface(
                        onClick = onToggleShield,
                        shape = RoundedCornerShape(50),
                        color = if (isShieldActive) ShieldEmerald.copy(alpha = 0.13f) else WarningAmber.copy(alpha = 0.13f),
                        border = BorderStroke(
                            0.75.dp,
                            if (isShieldActive) ShieldEmerald.copy(alpha = 0.35f) else WarningAmber.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.testTag("site_perms_shield_chip")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = "Toggle site shield",
                                tint = if (isShieldActive) ShieldEmerald else WarningAmber,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (isShieldActive) "Shield On" else "Paused",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (isShieldActive) ShieldEmerald else WarningAmber
                            )
                        }
                    }
                }
            }

            // Per-Site Display & Reading Settings (Remembered per domain)
            Text(
                text = "DISPLAY & READING",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                val hasCustomZoom = permission.textZoomPercent in 50..200
                val effectiveZoom = if (hasCustomZoom) permission.textZoomPercent else globalDefaultZoomPercent.coerceIn(50, 200)
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    // Text Zoom Row
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FormatSize,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(19.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Page Zoom",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = if (hasCustomZoom) "Remembered for ${tab.displayHost}" else "Using default ($effectiveZoom%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (hasCustomZoom) {
                                TextButton(
                                    onClick = { onUpdatePermission({ it.copy(textZoomPercent = 0) }, false) },
                                    modifier = Modifier.testTag("perm_zoom_reset")
                                ) {
                                    Text("Default", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = "$effectiveZoom%",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = {
                                    val next = (effectiveZoom - 10).coerceIn(50, 200)
                                    onUpdatePermission({ it.copy(textZoomPercent = next) }, false)
                                },
                                modifier = Modifier.testTag("perm_zoom_minus")
                            ) {
                                Icon(Icons.Filled.Remove, contentDescription = "Decrease zoom", modifier = Modifier.size(18.dp))
                            }
                            Slider(
                                value = effectiveZoom.toFloat(),
                                onValueChange = { raw ->
                                    val snapped = ((raw / 5f).roundToInt() * 5).coerceIn(50, 200)
                                    onUpdatePermission({ it.copy(textZoomPercent = snapped) }, false)
                                },
                                valueRange = 50f..200f,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("perm_zoom_slider")
                            )
                            IconButton(
                                onClick = {
                                    val next = (effectiveZoom + 10).coerceIn(50, 200)
                                    onUpdatePermission({ it.copy(textZoomPercent = next) }, false)
                                },
                                modifier = Modifier.testTag("perm_zoom_plus")
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = "Increase zoom", modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SitePermissionTriRow(
                        icon = Icons.Filled.DesktopWindows,
                        title = "Desktop Site",
                        subtitle = "Remember desktop or mobile layout for this site",
                        selected = permission.desktopModePolicy,
                        options = listOf(SitePermissionPolicy.DEFAULT, SitePermissionPolicy.ALLOW, SitePermissionPolicy.BLOCK),
                        labelFor = { policy ->
                            when (policy) {
                                SitePermissionPolicy.DEFAULT -> "Default"
                                SitePermissionPolicy.ALLOW -> "Desktop"
                                SitePermissionPolicy.BLOCK -> "Mobile"
                                else -> policy.label
                            }
                        },
                        tagPrefix = "perm_desktop",
                        onSelect = { policy ->
                            onUpdatePermission({ it.copy(desktopMode = policy.name) }, true)
                        }
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SitePermissionTriRow(
                        icon = Icons.Filled.DarkMode,
                        title = "Dark Mode",
                        subtitle = "Override webpage dark theme on this site",
                        selected = permission.darkModePolicy,
                        options = listOf(SitePermissionPolicy.DEFAULT, SitePermissionPolicy.ALLOW, SitePermissionPolicy.BLOCK),
                        labelFor = { policy ->
                            when (policy) {
                                SitePermissionPolicy.DEFAULT -> "Default"
                                SitePermissionPolicy.ALLOW -> "Dark"
                                SitePermissionPolicy.BLOCK -> "Light"
                                else -> policy.label
                            }
                        },
                        tagPrefix = "perm_dark_mode",
                        onSelect = { policy ->
                            onUpdatePermission({ it.copy(darkMode = policy.name) }, true)
                        }
                    )
                }
            }

            // Content & Script Permissions
            Text(
                text = "SITE CONTROLS",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    SitePermissionTriRow(
                        icon = Icons.Filled.Code,
                        title = "JavaScript",
                        subtitle = "Run interactive scripts on this site",
                        selected = permission.javascriptPolicy,
                        options = listOf(SitePermissionPolicy.DEFAULT, SitePermissionPolicy.ALLOW, SitePermissionPolicy.BLOCK),
                        tagPrefix = "perm_js",
                        onSelect = { policy ->
                            onUpdatePermission({ it.copy(javascript = policy.name) }, true)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SitePermissionTriRow(
                        icon = Icons.Filled.OpenInNew,
                        title = "Pop-ups & Redirects",
                        subtitle = "Allow opening new tabs automatically",
                        selected = permission.popupsPolicy,
                        options = listOf(SitePermissionPolicy.DEFAULT, SitePermissionPolicy.ALLOW, SitePermissionPolicy.BLOCK),
                        tagPrefix = "perm_popups",
                        onSelect = { policy ->
                            onUpdatePermission({ it.copy(popups = policy.name) }, false)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SitePermissionTriRow(
                        icon = Icons.Filled.Cookie,
                        title = "Cookies & Storage",
                        subtitle = "Store sign-in sessions and site preferences",
                        selected = permission.cookiesPolicy,
                        options = listOf(SitePermissionPolicy.DEFAULT, SitePermissionPolicy.ALLOW, SitePermissionPolicy.BLOCK),
                        tagPrefix = "perm_cookies",
                        onSelect = { policy ->
                            onUpdatePermission({ it.copy(cookies = policy.name) }, true)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SitePermissionTriRow(
                        icon = Icons.Filled.PlayCircle,
                        title = "Media Autoplay",
                        subtitle = "Auto-play videos without tapping first",
                        selected = permission.autoplayPolicy,
                        options = listOf(SitePermissionPolicy.DEFAULT, SitePermissionPolicy.ALLOW, SitePermissionPolicy.BLOCK),
                        tagPrefix = "perm_autoplay",
                        onSelect = { policy ->
                            onUpdatePermission({ it.copy(autoplay = policy.name) }, false)
                        }
                    )
                }
            }

            // Hardware & Sensor Permissions
            Text(
                text = "DEVICE ACCESS",
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp, top = 2.dp)
            )
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    SitePermissionTriRow(
                        icon = Icons.Filled.CameraAlt,
                        title = "Camera",
                        subtitle = "Video calls and photo capture",
                        selected = permission.cameraPolicy,
                        options = listOf(SitePermissionPolicy.ASK, SitePermissionPolicy.ALLOW, SitePermissionPolicy.BLOCK),
                        tagPrefix = "perm_camera",
                        onSelect = { policy ->
                            onUpdatePermission({ it.copy(camera = policy.name) }, false)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SitePermissionTriRow(
                        icon = Icons.Filled.Mic,
                        title = "Microphone",
                        subtitle = "Voice input and audio calls",
                        selected = permission.microphonePolicy,
                        options = listOf(SitePermissionPolicy.ASK, SitePermissionPolicy.ALLOW, SitePermissionPolicy.BLOCK),
                        tagPrefix = "perm_mic",
                        onSelect = { policy ->
                            onUpdatePermission({ it.copy(microphone = policy.name) }, false)
                        }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SitePermissionTriRow(
                        icon = Icons.Filled.LocationOn,
                        title = "Location",
                        subtitle = "Share approximate or precise GPS location",
                        selected = permission.locationPolicy,
                        options = listOf(SitePermissionPolicy.ASK, SitePermissionPolicy.ALLOW, SitePermissionPolicy.BLOCK),
                        tagPrefix = "perm_location",
                        onSelect = { policy ->
                            onUpdatePermission({ it.copy(location = policy.name) }, false)
                        }
                    )
                }
            }

            // Per-Site Cookie Viewer & Manager
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Cookie,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(19.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Cookies for this site",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                            )
                            Text(
                                text = when (siteCookies.size) {
                                    0 -> "No cookies stored"
                                    1 -> "1 cookie stored"
                                    else -> "${siteCookies.size} cookies stored"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (siteCookies.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    siteCookies = onLoadCookies()
                                    cookiesExpanded = !cookiesExpanded
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("site_cookies_expand_button")
                            ) {
                                Icon(
                                    imageVector = if (cookiesExpanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                                    contentDescription = if (cookiesExpanded) "Hide cookies" else "View cookies"
                                )
                            }
                        }
                    }

                    if (cookiesExpanded && siteCookies.isNotEmpty()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                        siteCookies.forEachIndexed { idx, cookie ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = cookie.name,
                                        style = MonoCodeStyle.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val preview = if (cookie.value.length > 40) {
                                        cookie.value.take(40) + "…"
                                    } else {
                                        cookie.value.ifBlank { "(empty)" }
                                    }
                                    Text(
                                        text = preview,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onDeleteCookie(cookie.name)
                                        siteCookies = onLoadCookies()
                                    },
                                    modifier = Modifier
                                        .minimumInteractiveComponentSize()
                                        .testTag("site_cookie_delete_$idx")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Delete,
                                        contentDescription = "Delete cookie ${cookie.name}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            if (idx < siteCookies.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                            }
                        }
                        TextButton(
                            onClick = {
                                onClearSiteCookies()
                                siteCookies = onLoadCookies()
                                cookiesExpanded = false
                            },
                            modifier = Modifier
                                .align(Alignment.End)
                                .testTag("site_cookies_clear_all_button")
                        ) {
                            Text("Clear Site Cookies", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            // Bottom Actions: Clear Site Data + Reset Permissions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { onClearSiteData(); onDismiss() },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("site_perms_clear_data")
                ) {
                    Icon(Icons.Filled.DeleteSweep, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Clear Data")
                }
                OutlinedButton(
                    onClick = { onResetPermissions(); onDismiss() },
                    enabled = permission.hasAnyCustomOverride,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("site_perms_reset")
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Reset")
                }
            }
        }
    }
}

@Composable
private fun SitePermissionTriRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    selected: SitePermissionPolicy,
    options: List<SitePermissionPolicy>,
    labelFor: (SitePermissionPolicy) -> String = { it.label },
    tagPrefix: String,
    onSelect: (SitePermissionPolicy) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(19.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            options.forEach { option ->
                val isSelected = selected == option
                val accent = when (option) {
                    SitePermissionPolicy.ALLOW -> ShieldEmerald
                    SitePermissionPolicy.BLOCK -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.primary
                }
                Surface(
                    onClick = { onSelect(option) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(
                        width = if (isSelected) 1.2.dp else 0.8.dp,
                        color = if (isSelected) accent else Color.Transparent
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${tagPrefix}_${option.name.lowercase()}")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(vertical = 7.dp)
                    ) {
                        Text(
                            text = labelFor(option),
                            style = MaterialTheme.typography.labelMedium.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SitePermissionPromptDialog(
    prompt: PendingSitePermissionPrompt,
    onAllow: (rememberChoice: Boolean) -> Unit,
    onBlock: (rememberChoice: Boolean) -> Unit
) {
    var rememberChoice by remember(prompt.id) { mutableStateOf(true) }
    val requestedText = prompt.requestedKinds.joinToString(" & ") { it.label }

    AlertDialog(
        onDismissRequest = { onBlock(false) },
        icon = {
            Icon(
                imageVector = Icons.Filled.VerifiedUser,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp)
            )
        },
        title = {
            Text(
                text = "Allow $requestedText?",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = prompt.host,
                    style = MonoCodeStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "This site is requesting access to your device's ${requestedText.lowercase()}. You can change this anytime from the address bar lock icon.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Checkbox(
                        checked = rememberChoice,
                        onCheckedChange = { rememberChoice = it }
                    )
                    Text(
                        text = "Remember for ${prompt.host}",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAllow(rememberChoice) },
                modifier = Modifier.testTag("site_permission_allow_button")
            ) {
                Text("Allow")
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onBlock(rememberChoice) },
                modifier = Modifier.testTag("site_permission_block_button")
            ) {
                Text("Block")
            }
        }
    )
}
