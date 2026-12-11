package com.fevro.browser.ui.screens

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UnfoldMore
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fevro.browser.data.BrowserPreferencesState
import com.fevro.browser.data.DarkWebpageMode
import com.fevro.browser.data.OmniboxPosition
import com.fevro.browser.data.ReaderFontChoice
import com.fevro.browser.data.ReaderLineSpacing
import com.fevro.browser.data.ReaderPaperTheme
import com.fevro.browser.data.StartPageWallpaper
import com.fevro.browser.data.TabAutoArchivePeriod
import com.fevro.browser.data.TabLayoutMode
import com.fevro.browser.data.TabOpenPosition
import com.fevro.browser.data.ThemeMode
import com.fevro.browser.data.ToolbarShortcutAction
import com.fevro.browser.localization.LocalAppStrings
import com.fevro.browser.ui.components.iconForToolbarAction
import com.fevro.browser.ui.theme.AccentPreset
import com.fevro.browser.ui.theme.LocalIsDarkTheme
import com.fevro.browser.ui.theme.MonoCodeStyle
import com.fevro.browser.viewmodel.CustomizationSection
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun CustomizationScreen(
    section: CustomizationSection,
    preferences: BrowserPreferencesState,
    onSectionChange: (CustomizationSection) -> Unit,
    onUpdatePreferences: ((BrowserPreferencesState) -> BrowserPreferencesState) -> Unit,
    onRestoreDismissedMostVisited: () -> Unit,
    onOpenNewsFeedManager: () -> Unit = {},
    onOpenSettings: () -> Unit,
    onClose: () -> Unit
) {
    var homepageDraft by remember(preferences.customHomepageUrl) { mutableStateOf(preferences.customHomepageUrl) }
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val wallpaperPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val savedPath = persistPickedWallpaper(context, uri)
                if (savedPath != null) {
                    onUpdatePreferences {
                        it.copy(
                            startPageWallpaper = StartPageWallpaper.CUSTOM,
                            customWallpaperUri = savedPath
                        )
                    }
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.background,
                tonalElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        IconButton(
                            onClick = onClose,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("customization_close_button")
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Close customization")
                        }
                        Text(
                            text = strings.customization,
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("customization_jump_settings")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = strings.settings,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CustomizationSection.entries.forEach { sec ->
                            val selected = section == sec
                            val tabIcon = when (sec) {
                                CustomizationSection.THEME -> Icons.Rounded.Palette
                                CustomizationSection.START_PAGE -> Icons.Rounded.Home
                                CustomizationSection.NAVIGATION -> Icons.Rounded.Navigation
                                CustomizationSection.READER -> Icons.Rounded.MenuBook
                            }
                            Surface(
                                onClick = { onSectionChange(sec) },
                                shape = RoundedCornerShape(50),
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                },
                                border = if (selected) null else BorderStroke(
                                    0.75.dp,
                                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                ),
                                modifier = Modifier.testTag("customization_tab_${sec.name.lowercase()}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = tabIcon,
                                        contentDescription = null,
                                        tint = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = strings.customizationTabLabel(sec),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                        ),
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                    )
                }
            }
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
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (section) {
                    CustomizationSection.THEME -> {
                        item {
                            BrowserAppearancePreviewCard(preferences = preferences)
                        }

                        item { SettingsSectionTitle("Theme Mode") }
                        item {
                            val orderedModes = listOf(
                                ThemeMode.SYSTEM,
                                ThemeMode.LIGHT,
                                ThemeMode.DARK,
                                ThemeMode.AMOLED
                            )
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    orderedModes.forEach { mode ->
                                        val selected = preferences.themeMode == mode
                                        val modeIcon = when (mode) {
                                            ThemeMode.DARK -> Icons.Rounded.DarkMode
                                            ThemeMode.AMOLED -> Icons.Rounded.AutoAwesome
                                            ThemeMode.SYSTEM -> Icons.Rounded.PhoneAndroid
                                            ThemeMode.LIGHT -> Icons.Rounded.LightMode
                                        }
                                        Surface(
                                            onClick = { onUpdatePreferences { it.copy(themeMode = mode) } },
                                            shape = RoundedCornerShape(14.dp),
                                            color = if (selected) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                Color.Transparent
                                            },
                                            border = if (selected) {
                                                BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f))
                                            } else null,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("theme_mode_${mode.name.lowercase()}")
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                                modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)
                                            ) {
                                                Icon(
                                                    imageVector = modeIcon,
                                                    contentDescription = mode.label,
                                                    tint = if (selected) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = if (mode == ThemeMode.AMOLED) "AMOLED" else mode.label,
                                                    style = MaterialTheme.typography.labelSmall.copy(
                                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                    ),
                                                    color = if (selected) {
                                                        MaterialTheme.colorScheme.onPrimaryContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant
                                                    },
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            item {
                                SettingSwitchRow(
                                    title = "Material You Dynamic Color",
                                    checked = preferences.useDynamicColor,
                                    onCheckedChange = { v -> onUpdatePreferences { it.copy(useDynamicColor = v) } },
                                    tag = "custom_dynamic_color"
                                )
                            }
                        }

                        item { SettingsSectionTitle("Accent Palette") }
                        item {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "Active Accent",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(50),
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.8f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(9.dp)
                                                        .clip(CircleShape)
                                                        .background(preferences.accentPreset.swatchColor)
                                                        .border(
                                                            1.dp,
                                                            MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.45f),
                                                            CircleShape
                                                        )
                                                )
                                                Text(
                                                    text = if (preferences.useDynamicColor) {
                                                        "Dynamic You"
                                                    } else {
                                                        preferences.accentPreset.displayName
                                                    },
                                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                    }

                                    AccentPreset.entries.chunked(5).forEach { rowPresets ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceEvenly
                                        ) {
                                            rowPresets.forEach { preset ->
                                                val selected = preferences.accentPreset == preset && !preferences.useDynamicColor
                                                val isDarkSwatch = preset == AccentPreset.OBSIDIAN
                                                Column(
                                                    horizontalAlignment = Alignment.CenterHorizontally,
                                                    verticalArrangement = Arrangement.spacedBy(5.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(14.dp))
                                                        .clickable {
                                                            onUpdatePreferences {
                                                                it.copy(accentPreset = preset, useDynamicColor = false)
                                                            }
                                                        }
                                                        .padding(vertical = 4.dp, horizontal = 2.dp)
                                                        .testTag("accent_${preset.name.lowercase()}")
                                                ) {
                                                    Box(
                                                        contentAlignment = Alignment.Center,
                                                        modifier = Modifier
                                                            .size(42.dp)
                                                            .clip(CircleShape)
                                                            .background(preset.swatchColor)
                                                            .border(
                                                                width = if (selected) 2.5.dp else if (isDarkSwatch) 1.5.dp else 1.dp,
                                                                color = when {
                                                                    selected -> MaterialTheme.colorScheme.onBackground
                                                                    isDarkSwatch -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                                                                    else -> Color.White.copy(alpha = 0.2f)
                                                                },
                                                                shape = CircleShape
                                                            )
                                                    ) {
                                                        if (selected) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Check,
                                                                contentDescription = preset.displayName,
                                                                tint = if (preset.swatchColor.luminance() > 0.6f) Color.Black else Color.White,
                                                                modifier = Modifier.size(19.dp)
                                                            )
                                                        }
                                                    }
                                                    Text(
                                                        text = preset.displayName.substringBefore(" "),
                                                        style = MaterialTheme.typography.labelSmall.copy(
                                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                                        ),
                                                        color = if (selected) {
                                                            MaterialTheme.colorScheme.primary
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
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

                        item { SettingsSectionTitle("Start Page Wallpaper") }
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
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
                                                            wallpaperPicker.launch(
                                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                            )
                                                        } else {
                                                            onUpdatePreferences { it.copy(startPageWallpaper = wp) }
                                                        }
                                                    }
                                                    .padding(2.dp)
                                                    .testTag("wallpaper_${wp.name.lowercase()}")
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
                                                            if (preferences.customWallpaperUri.isNotBlank()) {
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

                                    if (preferences.startPageWallpaper != StartPageWallpaper.NONE) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (LocalIsDarkTheme.current) "Background Dim" else "Wallpaper Softness",
                                                    style = MaterialTheme.typography.labelMedium
                                                )
                                                Text("${preferences.wallpaperDimAmount}%", style = MonoCodeStyle)
                                            }
                                            Slider(
                                                value = preferences.wallpaperDimAmount.toFloat(),
                                                onValueChange = { v ->
                                                    onUpdatePreferences { it.copy(wallpaperDimAmount = v.roundToInt().coerceIn(0, 80)) }
                                                },
                                                valueRange = 0f..80f,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("wallpaper_dim_slider")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item { SettingsSectionTitle("Web Page Dark Mode") }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                DarkWebpageMode.entries.forEach { mode ->
                                    SelectableOptionCard(
                                        title = if (mode == DarkWebpageMode.ALWAYS) "Force Dark (Always)" else mode.label,
                                        selected = preferences.darkWebpageMode == mode,
                                        onClick = {
                                            onUpdatePreferences {
                                                it.copy(
                                                    darkWebpageMode = mode,
                                                    forceDarkWebPages = mode == DarkWebpageMode.ALWAYS
                                                )
                                            }
                                        },
                                        tag = "custom_dark_webpage_${mode.name.lowercase()}"
                                    )
                                }
                            }
                        }
                    }

                    CustomizationSection.START_PAGE -> {
                        item { SettingsSectionTitle("Start Page Sections") }
                        item {
                            SettingSwitchRow(
                                title = "Show Most Visited Sites",
                                checked = preferences.startPageShowMostVisited,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(startPageShowMostVisited = v) } },
                                tag = "setting_show_most_visited"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Show Start Page News",
                                checked = preferences.startPageShowNews,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(startPageShowNews = v) } },
                                tag = "setting_show_start_news"
                            )
                        }
                        item {
                            OutlinedButton(
                                onClick = onOpenNewsFeedManager,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("customization_open_news_manager_button")
                            ) {
                                Text("Manage News Feeds, RSS Sources & Filters")
                            }
                        }
                        if (preferences.dismissedMostVisitedHosts.isNotEmpty()) {
                            item {
                                OutlinedButton(
                                    onClick = onRestoreDismissedMostVisited,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("settings_restore_most_visited")
                                ) {
                                    Text("Restore ${preferences.dismissedMostVisitedHosts.size} Dismissed Most Visited Site(s)")
                                }
                            }
                        }

                        item { SettingsSectionTitle("Speed Dial Grid") }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Columns per Row: ${preferences.speedDialColumns}",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf(3, 4, 5).forEach { cols ->
                                            FilterChip(
                                                selected = preferences.speedDialColumns == cols,
                                                onClick = { onUpdatePreferences { it.copy(speedDialColumns = cols) } },
                                                label = { Text("$cols Columns") },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("speed_dial_cols_$cols")
                                            )
                                        }
                                    }
                                    // Mini visual grid preview
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        repeat(preferences.speedDialColumns) {
                                            Box(
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .height(28.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item { SettingsSectionTitle("Custom Homepage") }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text("Home Button URL (Optional)", style = MaterialTheme.typography.titleSmall)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        OutlinedTextField(
                                            value = homepageDraft,
                                            onValueChange = { homepageDraft = it },
                                            placeholder = { Text("https://example.com") },
                                            singleLine = true,
                                            trailingIcon = if (homepageDraft.isNotEmpty()) {
                                                {
                                                    IconButton(onClick = {
                                                        homepageDraft = ""
                                                        onUpdatePreferences { it.copy(customHomepageUrl = "") }
                                                    }) {
                                                        Icon(Icons.Rounded.Close, contentDescription = "Clear homepage")
                                                    }
                                                }
                                            } else null,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("custom_homepage_input")
                                        )
                                        Button(
                                            onClick = {
                                                onUpdatePreferences { it.copy(customHomepageUrl = homepageDraft.trim()) }
                                            },
                                            modifier = Modifier.testTag("custom_homepage_save")
                                        ) {
                                            Text("Save")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    CustomizationSection.NAVIGATION -> {
                        item { SettingsSectionTitle("Address Bar Position") }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OmniboxPosition.entries.forEach { pos ->
                                    SelectableOptionCard(
                                        title = pos.label,
                                        selected = preferences.omniboxPosition == pos,
                                        onClick = { onUpdatePreferences { it.copy(omniboxPosition = pos) } },
                                        tag = "omnibox_pos_${pos.name.lowercase()}"
                                    )
                                }
                            }
                        }

                        item { SettingsSectionTitle("Toolbar & Gestures") }
                        item {
                            SettingSwitchRow(
                                title = "Auto-Hide Toolbar on Scroll",
                                checked = preferences.autoHideToolbarOnScroll,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(autoHideToolbarOnScroll = v) } },
                                tag = "custom_auto_hide_toolbar"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Swipe Address Bar to Switch Tabs",
                                checked = preferences.swipeTabsEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(swipeTabsEnabled = v) } },
                                tag = "custom_swipe_tabs"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Swipe Up on URL Bar for Tabs",
                                checked = preferences.swipeUpUrlBarForTabs,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(swipeUpUrlBarForTabs = v) } },
                                tag = "custom_swipe_up_url_tabs"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Swipe Edge to Navigate Back / Forward",
                                checked = preferences.swipeNavigateEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(swipeNavigateEnabled = v) } },
                                tag = "custom_swipe_navigate"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Pull-to-Refresh Web Pages",
                                checked = preferences.pullToRefreshEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(pullToRefreshEnabled = v) } },
                                tag = "custom_pull_to_refresh"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Quick-Scroll Buttons",
                                checked = preferences.quickScrollButtonsEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(quickScrollButtonsEnabled = v) } },
                                tag = "custom_quick_scroll"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Volume-Key Page Scroll",
                                checked = preferences.volumeKeyScrollEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(volumeKeyScrollEnabled = v) } },
                                tag = "custom_volume_scroll"
                            )
                        }

                        item { SettingsSectionTitle("Bottom Quick Actions Menu") }
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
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
                                            text = "Always show above bottom bar",
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            color = MaterialTheme.colorScheme.onSurface,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Switch(
                                            checked = preferences.pinQuickActionsBar,
                                            onCheckedChange = { v ->
                                                onUpdatePreferences { it.copy(pinQuickActionsBar = v) }
                                            },
                                            modifier = Modifier.testTag("custom_pin_quick_actions_bar")
                                        )
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                    ) {
                                        ToolbarShortcutAction.QUICK_MENU_CANDIDATES.forEach { action ->
                                            val selected = action in preferences.bottomQuickActions
                                            FilterChip(
                                                selected = selected,
                                                onClick = {
                                                    onUpdatePreferences { prefs ->
                                                        prefs.copy(
                                                            bottomQuickActions = ToolbarShortcutAction.toggleQuickAction(
                                                                prefs.bottomQuickActions,
                                                                action
                                                            )
                                                        )
                                                    }
                                                },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = iconForToolbarAction(action),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                label = { Text(action.label) },
                                                modifier = Modifier.testTag("custom_quick_menu_${action.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item { SettingsSectionTitle("Toolbar Quick Action Shortcuts") }
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Button 1 • ${preferences.toolbarQuickAction1.label}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                    ) {
                                        ToolbarShortcutAction.entries.forEach { action ->
                                            FilterChip(
                                                selected = preferences.toolbarQuickAction1 == action,
                                                onClick = { onUpdatePreferences { it.copy(toolbarQuickAction1 = action) } },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = iconForToolbarAction(action),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                label = { Text(action.label) },
                                                modifier = Modifier.testTag("custom_shortcut_1_${action.name.lowercase()}")
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Button 2 • ${preferences.toolbarQuickAction2.label}",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState())
                                    ) {
                                        ToolbarShortcutAction.entries.forEach { action ->
                                            FilterChip(
                                                selected = preferences.toolbarQuickAction2 == action,
                                                onClick = { onUpdatePreferences { it.copy(toolbarQuickAction2 = action) } },
                                                leadingIcon = {
                                                    Icon(
                                                        imageVector = iconForToolbarAction(action),
                                                        contentDescription = null,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                },
                                                label = { Text(action.label) },
                                                modifier = Modifier.testTag("custom_shortcut_2_${action.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item { SettingsSectionTitle("Default Tab Switcher Layout") }
                        item {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                TabLayoutMode.entries.forEach { mode ->
                                    FilterChip(
                                        selected = preferences.tabLayoutMode == mode,
                                        onClick = { onUpdatePreferences { it.copy(tabLayoutMode = mode) } },
                                        label = { Text(mode.label) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("tab_layout_${mode.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        item { SettingsSectionTitle("New Tab Placement") }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                TabOpenPosition.entries.forEach { pos ->
                                    SelectableOptionCard(
                                        title = pos.label,
                                        selected = preferences.tabOpenPosition == pos,
                                        onClick = { onUpdatePreferences { it.copy(tabOpenPosition = pos) } },
                                        tag = "custom_tab_open_pos_${pos.name.lowercase()}"
                                    )
                                }
                            }
                        }

                        item { SettingsSectionTitle("Auto-Archive Inactive Tabs") }
                        item {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState())
                                        .padding(14.dp)
                                ) {
                                    TabAutoArchivePeriod.entries.forEach { period ->
                                        FilterChip(
                                            selected = preferences.tabAutoArchivePeriod == period,
                                            onClick = { onUpdatePreferences { it.copy(tabAutoArchivePeriod = period) } },
                                            label = { Text(period.label) },
                                            modifier = Modifier.testTag("tab_auto_archive_${period.name.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }

                    CustomizationSection.READER -> {
                        item {
                            ReaderStylePreviewCard(preferences = preferences)
                        }

                        item { SettingsSectionTitle("Reader Paper Theme") }
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ReaderPaperTheme.entries.forEach { paper ->
                                    FilterChip(
                                        selected = preferences.readerPaperTheme == paper,
                                        onClick = { onUpdatePreferences { it.copy(readerPaperTheme = paper) } },
                                        label = { Text(paper.label.substringAfter(" "), style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("reader_paper_${paper.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        item { SettingsSectionTitle("Typography & Spacing") }
                        item {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text("Font Family", style = MaterialTheme.typography.titleSmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ReaderFontChoice.entries.forEach { font ->
                                            FilterChip(
                                                selected = preferences.readerFontChoice == font,
                                                onClick = { onUpdatePreferences { it.copy(readerFontChoice = font) } },
                                                label = { Text(font.label) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("reader_font_${font.name.lowercase()}")
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Default Font Size", style = MaterialTheme.typography.titleSmall)
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text("${preferences.readerFontSizeSp} sp", style = MonoCodeStyle)
                                            TextButton(
                                                onClick = { onUpdatePreferences { it.copy(readerFontSizeSp = 18) } },
                                                enabled = preferences.readerFontSizeSp != 18,
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text("Reset")
                                            }
                                        }
                                    }
                                    Slider(
                                        value = preferences.readerFontSizeSp.toFloat(),
                                        onValueChange = { v ->
                                            onUpdatePreferences { it.copy(readerFontSizeSp = v.roundToInt().coerceIn(14, 24)) }
                                        },
                                        valueRange = 14f..24f,
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary,
                                            inactiveTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                            activeTickColor = Color.Transparent,
                                            inactiveTickColor = Color.Transparent
                                        ),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("reader_font_size_slider")
                                    )

                                    Text("Line Spacing", style = MaterialTheme.typography.titleSmall)
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        ReaderLineSpacing.entries.forEach { sp ->
                                            FilterChip(
                                                selected = preferences.readerLineSpacing == sp,
                                                onClick = { onUpdatePreferences { it.copy(readerLineSpacing = sp) } },
                                                label = { Text(sp.label) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("reader_spacing_${sp.name.lowercase()}")
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item { SettingsSectionTitle("Focus & Eye Comfort") }
                        item {
                            SettingSwitchRow(
                                title = "Bionic Focus Reading",
                                checked = preferences.readerBionicReadingEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(readerBionicReadingEnabled = v) } },
                                tag = "custom_reader_bionic"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Keep Screen On While Reading",
                                checked = preferences.keepScreenOnInReader,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(keepScreenOnInReader = v) } },
                                tag = "custom_reader_keep_awake"
                            )
                        }
                        item {
                            SettingSwitchRow(
                                title = "Eye-Care Night Warmth Filter",
                                checked = preferences.eyeCareFilterEnabled,
                                onCheckedChange = { v -> onUpdatePreferences { it.copy(eyeCareFilterEnabled = v) } },
                                tag = "custom_eye_care_enabled"
                            )
                        }
                        if (preferences.eyeCareFilterEnabled) {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("Warmth Intensity", style = MaterialTheme.typography.titleSmall)
                                            Text("${preferences.eyeCareWarmthPercent}%", style = MonoCodeStyle)
                                        }
                                        Slider(
                                            value = preferences.eyeCareWarmthPercent.toFloat(),
                                            onValueChange = { v ->
                                                onUpdatePreferences { it.copy(eyeCareWarmthPercent = v.roundToInt().coerceIn(10, 60)) }
                                            },
                                            valueRange = 10f..60f,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("custom_eye_care_slider")
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Cross-link to Browser Settings
                item {
                    Surface(
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("customization_open_settings_card")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Tune,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Browser Settings",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

@Composable
private fun BrowserAppearancePreviewCard(preferences: BrowserPreferencesState) {
    val isTopBar = preferences.omniboxPosition == OmniboxPosition.TOP
    val accent = MaterialTheme.colorScheme.primary
    val hasWallpaper = preferences.startPageWallpaper != StartPageWallpaper.NONE

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Live preview",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f)
                ) {
                    Text(
                        text = "${preferences.themeMode.label} • ${preferences.startPageWallpaper.label}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }

            // Miniature Browser Preview with Active Wallpaper & Chrome Position
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.background,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.8f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    if (hasWallpaper) {
                        StartPageWallpaperBackdrop(
                            wallpaper = preferences.startPageWallpaper,
                            customUri = preferences.customWallpaperUri,
                            dimAlpha = (preferences.wallpaperDimAmount / 100f).coerceIn(0f, 0.72f),
                            modifier = Modifier.matchParentSize()
                        )
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val miniOmnibox: @Composable () -> Unit = {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.94f))
                                    .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                    .padding(horizontal = 10.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = "fevro.browser",
                                    style = MonoCodeStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .border(1.5.dp, accent, RoundedCornerShape(5.dp))
                                )
                            }
                        }

                        if (isTopBar) miniOmnibox()

                        val isDarkPreview = LocalIsDarkTheme.current
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(
                                    when {
                                        hasWallpaper && isDarkPreview -> Color.Black.copy(alpha = 0.24f)
                                        hasWallpaper && !isDarkPreview -> Color.White.copy(alpha = 0.72f)
                                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    }
                                )
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(7.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(0.45f)
                                    .height(9.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(
                                        when {
                                            hasWallpaper && isDarkPreview -> Color.White.copy(alpha = 0.88f)
                                            else -> accent.copy(alpha = 0.78f)
                                        }
                                    )
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                repeat(4) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(22.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(
                                                when {
                                                    hasWallpaper && isDarkPreview -> Color.White.copy(alpha = 0.16f)
                                                    hasWallpaper && !isDarkPreview -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
                                                    else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)
                                                }
                                            )
                                    )
                                }
                            }
                        }

                        if (!isTopBar) miniOmnibox()
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderStylePreviewCard(preferences: BrowserPreferencesState) {
    val (bg, fg) = when (preferences.readerPaperTheme) {
        ReaderPaperTheme.LIGHT -> Color(0xFFFAFAFA) to Color(0xFF18181B)
        ReaderPaperTheme.SEPIA -> Color(0xFFF5ECD7) to Color(0xFF3E2F1C)
        ReaderPaperTheme.DARK -> Color(0xFF1A1D24) to Color(0xFFE5E7EB)
        ReaderPaperTheme.AMOLED -> Color(0xFF000000) to Color(0xFFE5E7EB)
    }
    val fontFamily = when (preferences.readerFontChoice) {
        ReaderFontChoice.SANS -> FontFamily.SansSerif
        ReaderFontChoice.SERIF -> FontFamily.Serif
        ReaderFontChoice.MONO -> FontFamily.Monospace
    }
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = bg,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Reader Mode Preview",
                color = fg,
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = (preferences.readerFontSizeSp + 2).sp
            )
            Text(
                text = "Distraction-free articles adapt instantly to your preferred paper tone, font, and comfortable line spacing.",
                color = fg.copy(alpha = 0.85f),
                fontFamily = fontFamily,
                fontSize = preferences.readerFontSizeSp.coerceAtMost(20).sp,
                lineHeight = (preferences.readerFontSizeSp.coerceAtMost(20) * preferences.readerLineSpacing.multiplier).sp
            )
        }
    }
}

@Composable
internal fun SettingsSectionTitle(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelMedium.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.3.sp
        ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, start = 4.dp, bottom = 2.dp)
    )
}

@Composable
internal fun SettingSwitchRow(
    title: String,
    subtitle: String = "",
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String? = null
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        border = BorderStroke(
            width = 0.75.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onCheckedChange(!checked) }
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = if (tag != null) Modifier.testTag(tag) else Modifier
            )
        }
    }
}

@Composable
internal fun SelectableOptionCard(
    title: String,
    subtitle: String = "",
    selected: Boolean,
    onClick: () -> Unit,
    tag: String? = null
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = 0.dp,
        border = BorderStroke(
            width = if (selected) 1.dp else 0.75.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (tag != null) Modifier.testTag(tag) else Modifier)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (subtitle.isNotBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                    .border(
                        width = 1.25.dp,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        shape = CircleShape
                    )
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Selected",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(13.dp)
                    )
                }
            }
        }
    }
}
