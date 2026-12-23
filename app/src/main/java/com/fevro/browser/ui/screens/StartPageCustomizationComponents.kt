package com.fevro.browser.ui.screens

import android.net.Uri
import android.os.Build
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fevro.browser.data.BookmarkEntity
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.ShortcutTileShape
import com.fevro.browser.data.ShortcutTileStyle
import com.fevro.browser.data.StartPageStyle
import com.fevro.browser.data.StartPageWallpaper
import com.fevro.browser.ui.components.CircularBrandSiteIcon
import com.fevro.browser.ui.components.FavoriteSiteIcon
import com.fevro.browser.ui.theme.LocalIsDarkTheme
import com.fevro.browser.ui.theme.MonoCodeStyle
import kotlin.math.roundToInt

internal fun resolveShortcutTileShape(shape: ShortcutTileShape): Shape = when (shape) {
    ShortcutTileShape.ROUNDED -> RoundedCornerShape(16.dp)
    ShortcutTileShape.CIRCLE -> CircleShape
    ShortcutTileShape.SOFT -> RoundedCornerShape(10.dp)
}

@Composable
internal fun resolveShortcutTileContainerColors(
    style: ShortcutTileStyle,
    isDark: Boolean,
    hasWallpaper: Boolean
): Pair<Color, BorderStroke?> = when (style) {
    ShortcutTileStyle.SURFACE -> {
        val bg = MaterialTheme.colorScheme.surface.copy(alpha = if (isDark) 0.78f else 0.94f)
        val border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDark) 0.5f else 0.72f)
        )
        bg to border
    }
    ShortcutTileStyle.GLASS -> {
        val bg = if (isDark) {
            Color.White.copy(alpha = if (hasWallpaper) 0.14f else 0.08f)
        } else {
            Color.White.copy(alpha = if (hasWallpaper) 0.52f else 0.70f)
        }
        val border = BorderStroke(
            width = 0.85.dp,
            color = if (isDark) {
                Color.White.copy(alpha = if (hasWallpaper) 0.24f else 0.14f)
            } else {
                Color.White.copy(alpha = 0.78f)
            }
        )
        bg to border
    }
    ShortcutTileStyle.MINIMAL -> Color.Transparent to null
}

@Composable
internal fun StartPageLivePreviewCard(
    preferences: BrowserPreferencesState,
    speedDials: List<BookmarkEntity>,
    modifier: Modifier = Modifier
) {
    val isDark = LocalIsDarkTheme.current
    val hasWallpaper = preferences.startPageWallpaper != StartPageWallpaper.NONE
    val tileShape = resolveShortcutTileShape(preferences.shortcutTileShape)
    val (tileBg, tileBorder) = resolveShortcutTileContainerColors(
        style = preferences.shortcutTileStyle,
        isDark = isDark,
        hasWallpaper = hasWallpaper
    )
    val cols = preferences.speedDialColumns.coerceIn(3, 5)
    val previewLabels = remember(speedDials, cols) {
        if (speedDials.isNotEmpty()) {
            speedDials.take(cols).map { it.title to it.url }
        } else {
            listOf(
                "Wiki" to "https://wikipedia.org",
                "GitHub" to "https://github.com",
                "News" to "https://news.ycombinator.com",
                "Maps" to "https://maps.google.com",
                "Docs" to "https://developer.android.com"
            ).take(cols)
        }
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("start_page_live_preview_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Start Page Preview",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${if (preferences.startPageStyle == StartPageStyle.MODERN) "Modern" else "Classic"} • ${preferences.startPageWallpaper.label}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (hasWallpaper) {
                        StartPageWallpaperBackdrop(
                            wallpaper = preferences.startPageWallpaper,
                            customUri = preferences.customWallpaperUri,
                            dimAlpha = (preferences.wallpaperDimAmount / 100f).coerceIn(0f, 0.85f),
                            blurRadiusDp = preferences.wallpaperBlurAmount,
                            isDarkTheme = isDark,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        // Mini search capsule
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = if (hasWallpaper) 0.90f else 1f),
                            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "Search or enter URL",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        if (preferences.startPageShowShortcuts) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                previewLabels.forEach { (title, url) ->
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (preferences.startPageStyle == StartPageStyle.MODERN) {
                                            CircularBrandSiteIcon(
                                                title = title,
                                                url = url,
                                                size = 32.dp,
                                                isDarkTheme = isDark
                                            )
                                        } else {
                                            Surface(
                                                shape = tileShape,
                                                color = tileBg,
                                                border = tileBorder,
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    FavoriteSiteIcon(
                                                        title = title,
                                                        url = url,
                                                        size = 18.dp,
                                                        showOuterBubble = false
                                                    )
                                                }
                                            }
                                        }
                                        if (preferences.showShortcutLabels) {
                                            Text(
                                                text = title,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (hasWallpaper && isDark) {
                                                    Color.White.copy(alpha = 0.9f)
                                                } else {
                                                    MaterialTheme.colorScheme.onBackground.copy(alpha = 0.88f)
                                                },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StartPageLayoutPickerCard(
    selectedStyle: StartPageStyle,
    onSelectStyle: (StartPageStyle) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            StartPageStyle.entries.forEach { style ->
                val selected = selectedStyle == style
                Surface(
                    onClick = { onSelectStyle(style) },
                    shape = RoundedCornerShape(14.dp),
                    color = if (selected) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                    },
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 0.75.dp,
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("start_page_style_${style.name.lowercase()}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = style.label,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            Text(
                                text = style.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selected) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun StartPageWallpaperPickerCard(
    preferences: BrowserPreferencesState,
    onSelectWallpaper: (StartPageWallpaper) -> Unit,
    onPickCustomPhoto: () -> Unit,
    onRemoveCustomPhoto: () -> Unit,
    onDimChange: (Int) -> Unit,
    onBlurChange: (Int) -> Unit,
    tagPrefix: String = "wallpaper"
) {
    val isDark = LocalIsDarkTheme.current
    val hasWallpaper = preferences.startPageWallpaper != StartPageWallpaper.NONE
    val hasCustomPhoto = preferences.customWallpaperUri.isNotBlank()

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StartPageWallpaper.entries.forEach { wp ->
                    val isSelected = preferences.startPageWallpaper == wp
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (wp == StartPageWallpaper.CUSTOM) {
                                    if (hasCustomPhoto && !isSelected) {
                                        onSelectWallpaper(StartPageWallpaper.CUSTOM)
                                    } else {
                                        onPickCustomPhoto()
                                    }
                                } else {
                                    onSelectWallpaper(wp)
                                }
                            }
                            .padding(2.dp)
                            .testTag("${tagPrefix}_${wp.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(width = 64.dp, height = 84.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(14.dp)
                                )
                        ) {
                            when (wp) {
                                StartPageWallpaper.NONE -> {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .background(MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Block,
                                            contentDescription = "No wallpaper",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                }
                                StartPageWallpaper.CUSTOM -> {
                                    if (hasCustomPhoto) {
                                        StartPageWallpaperBackdrop(
                                            wallpaper = StartPageWallpaper.CUSTOM,
                                            customUri = preferences.customWallpaperUri,
                                            dimAlpha = 0.2f,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Image,
                                                contentDescription = "Pick custom wallpaper",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    StartPageWallpaperBackdrop(
                                        wallpaper = wp,
                                        customUri = "",
                                        dimAlpha = 0.1f,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                            if (isSelected) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primary)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                        Text(
                            text = if (wp == StartPageWallpaper.CUSTOM) "Photo" else wp.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            ),
                            color = if (isSelected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
            }

            if (preferences.startPageWallpaper == StartPageWallpaper.CUSTOM || hasCustomPhoto) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onPickCustomPhoto,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("${tagPrefix}_change_photo")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (hasCustomPhoto) "Change Photo" else "Choose Photo")
                    }
                    if (hasCustomPhoto) {
                        TextButton(
                            onClick = onRemoveCustomPhoto,
                            modifier = Modifier.testTag("${tagPrefix}_remove_photo")
                        ) {
                            Text("Remove", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }

            if (hasWallpaper) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isDark) "Background Dim" else "Wallpaper Softness",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text("${preferences.wallpaperDimAmount}%", style = MonoCodeStyle)
                    }
                    Slider(
                        value = preferences.wallpaperDimAmount.toFloat(),
                        onValueChange = { v -> onDimChange(v.roundToInt().coerceIn(0, 80)) },
                        valueRange = 0f..80f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${tagPrefix}_dim_slider")
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) "Background Blur" else "Soft Haze",
                            style = MaterialTheme.typography.labelMedium
                        )
                        Text("${preferences.wallpaperBlurAmount}", style = MonoCodeStyle)
                    }
                    Slider(
                        value = preferences.wallpaperBlurAmount.toFloat(),
                        onValueChange = { v -> onBlurChange(v.roundToInt().coerceIn(0, 24)) },
                        valueRange = 0f..24f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("${tagPrefix}_blur_slider")
                    )
                }
            }
        }
    }
}

@Composable
internal fun QuickShortcutTilesSettingsCard(
    preferences: BrowserPreferencesState,
    onUpdatePreferences: ((BrowserPreferencesState) -> BrowserPreferencesState) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Columns per row
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Columns per Row",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(3, 4, 5).forEach { cols ->
                        FilterChip(
                            selected = preferences.speedDialColumns == cols,
                            onClick = { onUpdatePreferences { it.copy(speedDialColumns = cols) } },
                            label = {
                                Text(
                                    text = "$cols",
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("speed_dial_cols_$cols")
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Tile shape
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tile Shape",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShortcutTileShape.entries.forEach { shape ->
                        val selected = preferences.shortcutTileShape == shape
                        val previewShape = resolveShortcutTileShape(shape)
                        Surface(
                            onClick = { onUpdatePreferences { it.copy(shortcutTileShape = shape) } },
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 0.75.dp,
                                color = if (selected) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shortcut_shape_${shape.name.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(previewShape)
                                        .background(
                                            if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                            else MaterialTheme.colorScheme.surfaceVariant
                                        )
                                        .border(
                                            width = 1.5.dp,
                                            color = if (selected) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                                            shape = previewShape
                                        )
                                )
                                Text(
                                    text = shape.label,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                    ),
                                    color = if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

            // Tile style
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Tile Style",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Medium)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ShortcutTileStyle.entries.forEach { style ->
                        val selected = preferences.shortcutTileStyle == style
                        FilterChip(
                            selected = selected,
                            onClick = { onUpdatePreferences { it.copy(shortcutTileStyle = style) } },
                            label = {
                                Text(
                                    text = style.label,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("shortcut_style_${style.name.lowercase()}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun ManageQuickShortcutsCard(
    speedDials: List<BookmarkEntity>,
    onAddClick: () -> Unit,
    onEditClick: (BookmarkEntity) -> Unit,
    onDeleteClick: (Long) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(0.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Pinned Shortcuts (${speedDials.size})",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                )
                TextButton(
                    onClick = onAddClick,
                    modifier = Modifier.testTag("manage_shortcuts_add_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add")
                }
            }

            if (speedDials.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 18.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "No pinned shortcuts yet. Tap Add to pin your favorite sites.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                speedDials.forEachIndexed { index, shortcut ->
                    if (index > 0) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                    val hostLabel = remember(shortcut.url) {
                        runCatching { Uri.parse(shortcut.url).host?.removePrefix("www.") }
                            .getOrNull()
                            .orEmpty()
                            .ifBlank { shortcut.url }
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onEditClick(shortcut) }
                            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
                            .testTag("manage_shortcut_row_${shortcut.id}"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                FavoriteSiteIcon(
                                    title = shortcut.title,
                                    url = shortcut.url,
                                    size = 20.dp,
                                    showOuterBubble = false
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = shortcut.title,
                                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = hostLabel,
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onEditClick(shortcut) },
                            modifier = Modifier.testTag("manage_shortcut_edit_${shortcut.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit ${shortcut.title}",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        IconButton(
                            onClick = { onDeleteClick(shortcut.id) },
                            modifier = Modifier.testTag("manage_shortcut_delete_${shortcut.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Remove ${shortcut.title}",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}

@Composable
internal fun AddOrEditShortcutDialog(
    initialTitle: String = "",
    initialUrl: String = "",
    isEditing: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (title: String, url: String) -> Unit
) {
    var title by remember(initialTitle, initialUrl) { mutableStateOf(initialTitle) }
    var url by remember(initialTitle, initialUrl) { mutableStateOf(initialUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isEditing) "Edit Shortcut" else "Add Shortcut") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shortcut_dialog_title")
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("URL (e.g. wikipedia.org)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("shortcut_dialog_url")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.trim().ifBlank { url.trim() }, url.trim()) },
                enabled = url.isNotBlank(),
                modifier = Modifier.testTag("shortcut_dialog_save")
            ) {
                Text(if (isEditing) "Save" else "Add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
